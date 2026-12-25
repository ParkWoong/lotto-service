import { expect, test } from "@playwright/test";

test("푸터 링크로 개인정보처리방침, 언어마다 그 언어로", async ({ page }) => {
  await page.goto("/ko");
  await page.locator("footer").getByRole("link", { name: "개인정보처리방침" }).click();
  await expect(page).toHaveURL(/\/ko\/privacy$/);
  await expect(page.getByRole("heading", { level: 1, name: "개인정보처리방침" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Google 광고 설정" })).toHaveAttribute("href", "https://adssettings.google.com");

  await page.getByRole("link", { name: "日本語" }).click();
  await expect(page).toHaveURL(/\/ja\/privacy$/);
  await expect(page.getByRole("heading", { level: 1, name: "プライバシーポリシー" })).toBeVisible();
  await page.getByRole("link", { name: "English" }).click();
  await expect(page).toHaveURL(/\/en\/privacy$/);
  await expect(page.getByRole("heading", { level: 1, name: "Privacy Policy" })).toBeVisible();
  for (const part of ["main:visible", "footer:visible"]) {
    expect(await page.locator(part).innerText()).not.toMatch(/[\u3131-\u318E\uAC00-\uD7A3\u3040-\u30FF]/);
  }
});
