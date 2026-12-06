import { expect, test } from "@playwright/test";

test("홈 등수 표, Powerball 이름 번호와 AI 설명", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("table")).toHaveCount(4);
  for (const game of ["ロト6", "ロト7", "Powerball", "Mega Millions"]) {
    await expect(page.getByRole("table", { name: `${game} 최근 10회 등수` })).toBeVisible();
  }

  await page.getByRole("link", { name: "Powerball", exact: true }).click();
  await expect(page).toHaveURL(/\/usa\/powerball$/);

  const picks = page.getByRole("region", { name: "번호 만들기" });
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
