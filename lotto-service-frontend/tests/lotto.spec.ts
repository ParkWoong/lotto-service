import { expect, test } from "@playwright/test";

test.describe("한국어", () => {
  test.use({ locale: "ko-KR" });

  test("메인 나라 카드, 미국 페이지 파워볼 이름 번호와 AI 설명", async ({ page }) => {
    await page.goto("/");
    await expect(page).toHaveURL(/\/ko$/);
    for (const country of ["한국", "일본", "미국", "호주"]) {
      await expect(page.getByRole("heading", { name: country, exact: true })).toBeVisible();
    }

    // 나라로 들어가면 그 나라 언어(미국 → 영어), 언어 전환으로 다시 한국어
    await page.getByRole("navigation", { name: "나라 선택" }).getByRole("link", { name: "미국" }).click();
    await expect(page).toHaveURL(/\/en\/usa$/);
    await page.getByRole("link", { name: "한국어" }).click();
    await expect(page).toHaveURL(/\/ko\/usa$/);
    await expect(page.getByRole("heading", { name: "메가밀리언", exact: true })).toBeVisible();
    await expect(page.getByRole("table", { name: "메가밀리언 최근 5회 등수별 카운트" })).toBeVisible();

    await page.getByRole("navigation", { name: "게임" }).getByRole("link", { name: "파워볼" }).click();
    await expect(page).toHaveURL(/\/ko\/usa\/powerball$/);
    await expect(page.getByRole("table", { name: "파워볼 최근 5회 등수별 카운트" })).toBeVisible();

    const picks = page.getByRole("region", { name: "내 번호 만들기" });
    await picks.getByLabel("번호 만들기 방식").selectOption({ label: "내 이름" });
    await picks.getByLabel("세트 수").selectOption("2");
    const name = picks.getByLabel("이름 (정규화 후 최대 20자)");
    const create = picks.getByRole("button", { name: "번호 만들기", exact: true });
    const numbers = picks.locator("ol li p");

    await name.fill("홍길동");
    await create.click();
    await expect(numbers).toHaveCount(2);
    await expect(numbers.first()).toContainText("추가 번호");
    const firstSets = await numbers.allTextContents();

    await name.fill(" 홍길동 ");
    const responsePromise = page.waitForResponse((response) =>
      response.url().endsWith("/api/usa/powerball/picks") && response.request().method() === "POST",
    );
    await create.click();
    expect((await responsePromise).ok()).toBe(true);
    await expect(numbers).toHaveText(firstSets);
    await expect(page.getByRole("heading", { name: "AI 설명" })).toBeVisible();
    await expect(page.getByText("추첨은 무작위이며 어떤 방식도 당첨 확률을 바꾸지 않습니다.")).toBeVisible();
  });
});

// U-10: 일본어 · 영어 페이지에는 한글이 보이지 않는다 (언어 전환 링크 "한국어"만 예외).
const hangul = /[\u3131-\u318E\uAC00-\uD7A3]/;

test.describe("일본어", () => {
  test.use({ locale: "ja-JP" });

  test("브라우저 언어로 /ja, 페이지에 한글 없음", async ({ page }) => {
    await page.goto("/korea");
    await expect(page).toHaveURL(/\/ja\/korea$/);
    await expect(page.locator("html")).toHaveAttribute("lang", "ja");
    await expect(page.getByRole("heading", { name: "ロト6/45", exact: true })).toBeVisible();
    await expect(page.getByRole("heading", { name: "AIの説明" })).toBeVisible();
    for (const part of ["main", "footer", ".country-tabs"]) {
      expect(await page.locator(part).innerText()).not.toMatch(hangul);
    }
  });
});

test.describe("영어", () => {
  test.use({ locale: "en-US" });

  test("/en 미국 페이지, 한글 · 가나 없음, 언어 전환", async ({ page }) => {
    await page.goto("/en/usa/powerball");
    await expect(page.getByRole("table", { name: "Powerball prize counts by division (last 5 draws)" })).toBeVisible();
    await expect(page.getByRole("heading", { name: "AI explanation" })).toBeVisible();
    for (const part of ["main", "footer", ".country-tabs"]) {
      expect(await page.locator(part).innerText()).not.toMatch(/[\u3131-\u318E\uAC00-\uD7A3\u3040-\u30FF]/);
    }
    await page.getByRole("navigation", { name: "Language" }).getByRole("link", { name: "日本語" }).click();
    await expect(page).toHaveURL(/\/ja\/usa\/powerball$/);
    await expect(page.getByRole("table", { name: "パワーボール 直近5回の等級別件数" })).toBeVisible();
  });
});

// T-019: 최신 결과 날짜 → 회차 페이지, 이전 회차 이동, 언어별 대체 주소(hreflang)
test.describe("회차 페이지", () => {
  test.use({ locale: "ko-KR" });

  test("한국 최신 회차 페이지와 hreflang", async ({ page }) => {
    await page.goto("/ko/korea");
    await page.locator(".latest").getByRole("link").first().click();
    await expect(page).toHaveURL(/\/ko\/korea\/lotto645\/draws\/\d{4}-\d{2}-\d{2}$/);
    const heading = page.getByRole("heading", { level: 1 });
    await expect(heading).toContainText("로또 6/45");
    await expect(heading).toContainText("당첨 번호");
    await expect(page.locator('link[rel="alternate"][hreflang="ja"]')).toHaveAttribute("href", /\/ja\/korea\/lotto645\/draws\//);
    await expect(page).toHaveTitle(/당첨 번호.*\| AI 로또 생성기$/);

    const before = await heading.textContent();
    await page.getByRole("link", { name: "← 이전 회차" }).click();
    await expect(heading).not.toHaveText(before ?? "");
  });
});
