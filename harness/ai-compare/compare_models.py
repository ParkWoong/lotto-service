"""T-015: 같은 프롬프트를 두 Ollama 모델에 보내 비교한다 (A§6-3-2).

프롬프트는 서비스 템플릿(prompts/strategy.txt)에 StrategyService와 같은 방식의 요약
(현재 규칙 시대 회차, 본번호 빈도 · 미출현 상위 N, 최근 판정 회차 성적)을 채운다.
요약 규칙은 StrategyService.poolSummary · feedback 을 옮긴 것이다 (성적은 아직 없어서 "-").

사용: python3 compare_models.py <out.json> <model> [<model> ...]
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.request

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
BACKEND = os.path.join(ROOT, "lotto-service-backend")
OLLAMA = "http://100.94.80.30:11434"  # A§6-3-1
TOP = 5            # lotto.ai.summary-top-numbers
FEEDBACK = 10      # lotto.ai.feedback-draws
# application.yml lotto.games.*.rules 마지막 시대 (game: name, main(min,max,count), extra(min,max,count,pool), valid-from)
GAMES = {
    "loto6": ("ロト6", (1, 43, 6), (1, 43, 1, "SAME"), "2000-10-05"),
    "loto7": ("ロト7", (1, 37, 7), (1, 37, 2, "SAME"), "2013-04-05"),
    "powerball": ("Powerball", (1, 69, 5), (1, 26, 1, "SEPARATE"), "2015-10-07"),
    "megamillions": ("Mega Millions", (1, 70, 5), (1, 24, 1, "SEPARATE"), "2025-04-08"),
    "lotto645": ("로또 6/45", (1, 45, 6), (1, 45, 1, "SAME"), "2002-12-07"),
}
OFFSETS = [0, 10]  # 다음 회차, 10회 전 시점 → 5게임 × 2 = 10개


def secret(key):
    for line in open(os.path.join(BACKEND, ".env.secret")):
        if line.startswith(key + "="):
            return line.split("=", 1)[1].strip().strip("'\"")
    raise KeyError(key)


def query(sql):
    out = subprocess.run(["docker", "exec", "-e", "MYSQL_PWD=" + secret("DB_PASSWORD"), "lotto-mysql",
                          "mysql", "-ulotto", "lotto", "-N", "-B", "-e", sql],
                         capture_output=True, text=True, check=True).stdout
    return [row.split("\t") for row in out.splitlines()]


def top(counts, start, omit_zero):
    idx = [i for i in range(len(counts)) if not omit_zero or counts[i] > 0]
    idx.sort(key=lambda i: -counts[i])  # 안정 정렬: 같은 값은 작은 번호 먼저 (Java sorted와 같음)
    return ",".join(str(start + i) for i in idx[:TOP])


def summary(lo, hi, history):
    if not history:
        return "-"
    appear = [0] * (hi - lo + 1)
    skipped = [len(history)] * len(appear)
    for i, numbers in enumerate(history):
        for n in numbers:
            skipped[n - lo] = min(skipped[n - lo], i)
            appear[n - lo] += 1
    return top(appear, lo, True) + " / " + top(skipped, lo, False)


def prompts():
    template = open(os.path.join(BACKEND, "src/main/resources/prompts/strategy.txt"), encoding="utf-8").read()
    template = re.sub(r"%[sd]", "{}", template)
    result = []
    for game, (name, main, extra, era) in GAMES.items():
        rows = query(f"select draw_date, main_numbers, extra_numbers from draw where game='{game}' "
                     f"and draw_date >= '{era}' order by draw_date desc")
        for offset in OFFSETS:
            history = rows[offset:]
            mains = [[int(n) for n in r[1].split(",")] for r in history]
            extras = [[int(n) for n in r[2].split(",") if n] for r in history]
            feedback = "\n".join(f"{r[0]},-,-,-" for r in history[:FEEDBACK]) or "-"
            text = template.format(name, main[2], main[0], main[1], extra[2], extra[0], extra[1], extra[3],
                                   len(history), summary(main[0], main[1], mains),
                                   summary(extra[0], extra[1], extras) if extra[3] == "SEPARATE" else "-",
                                   feedback)
            result.append({"game": game, "offset": offset, "prompt": text})
    return result


def ask(model, prompt):
    weight = {"type": "number", "minimum": 0, "maximum": 1}
    body = {"model": model, "stream": False, "think": False, "keep_alive": "30m", "options": {"temperature": 0.2},
            "format": {"type": "object", "properties": {
                "cold_weight": weight, "hot_weight": weight,
                "recent_window": {"type": "integer", "minimum": 5, "maximum": 50},
                "reason": {"type": "string", "maxLength": 200}},
                "required": ["cold_weight", "hot_weight", "recent_window", "reason"]},
            "messages": [{"role": "user", "content": prompt}]}
    request = urllib.request.Request(OLLAMA + "/api/chat", json.dumps(body).encode(), {"Content-Type": "application/json"})
    started = time.time()
    try:
        with urllib.request.urlopen(request, timeout=180) as response:  # lotto.ai.read-timeout
            data = json.load(response)
        return {"elapsed": round(time.time() - started, 1), "content": data["message"]["content"],
                "eval_count": data.get("eval_count"), "load_ms": (data.get("load_duration") or 0) // 1_000_000}
    except Exception as error:  # 서비스라면 fallback
        return {"elapsed": round(time.time() - started, 1), "error": type(error).__name__}


def check(answer, prompt):
    """형식 · 범위 (OllamaClient 재검증과 같은 범위), reason 속 숫자가 프롬프트에 있는지."""
    if "error" in answer:
        return {"valid": False, "fallback": True}
    try:
        value = json.loads(answer["content"])
        valid = (0 <= value["cold_weight"] <= 1 and 0 <= value["hot_weight"] <= 1
                 and 5 <= value["recent_window"] <= 50 and isinstance(value["reason"], str)
                 and 0 < len(value["reason"]) <= 200)
    except (ValueError, KeyError, TypeError):
        return {"valid": False, "fallback": True}
    cited = {int(n) for n in re.findall(r"\d+", value["reason"])}
    known = {int(n) for n in re.findall(r"\d+", prompt)}
    return {"valid": valid, "fallback": not valid, "cited": sorted(cited),
            "unknown": sorted(cited - known), "value": value}


def main():
    out, models = sys.argv[1], sys.argv[2:]
    cases = prompts()
    results = []
    for model in models:
        for case in cases:
            answer = ask(model, case["prompt"])
            results.append({"model": model, **case, **answer, **check(answer, case["prompt"])})
            print(model, case["game"], case["offset"], answer.get("elapsed"), answer.get("error", ""), flush=True)
        with urllib.request.urlopen(OLLAMA + "/api/ps", timeout=10) as response:
            loaded = json.load(response).get("models", [])
        results.append({"model": model, "ps": [{"name": m["name"], "size": m.get("size")} for m in loaded]})
    json.dump(results, open(out, "w"), ensure_ascii=False, indent=2)


if __name__ == "__main__":
    main()
