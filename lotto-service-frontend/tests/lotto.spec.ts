import { expect, test } from "@playwright/test";

test("메인 나라 카드, 미국 페이지 Powerball 이름 번호와 AI 설명", async ({ page }) => {
  await page.goto("/");
  for (const country of ["한국", "일본", "미국", "호주"]) {
    await expect(page.getByRole("heading", { name: country, exact: true })).toBeVisible();
  }

  await page.getByRole("navigation", { name: "나라 선택" }).getByRole("link", { name: "미국" }).click();
  await expect(page).toHaveURL(/\/usa$/);
  await expect(page.getByRole("heading", { name: "Mega Millions", exact: true })).toBeVisible();
  await expect(page.getByRole("table", { name: "Mega Millions 최근 5회 등수별 카운트" })).toBeVisible();

  await page.getByRole("navigation", { name: "게임" }).getByRole("link", { name: "Powerball" }).click();
  await expect(page).toHaveURL(/\/usa\/powerball$/);
  await expect(page.getByRole("table", { name: "Powerball 최근 5회 등수별 카운트" })).toBeVisible();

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
