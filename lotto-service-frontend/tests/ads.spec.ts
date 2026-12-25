import { expect, test } from "@playwright/test";

// NEXT_PUBLIC_ADSENSE_CLIENT · NEXT_PUBLIC_ADSENSE_RAIL_SLOT을 넣고 빌드한 서버에서만 확인한다.
test.skip(!process.env.NEXT_PUBLIC_ADSENSE_RAIL_SLOT, "광고 설정 없음");

test("넓은 화면만 본문 밖 좌우에 광고를 한 번씩 요청", async ({ page }) => {
  // 실제 광고는 부르지 않는다 (테스트 노출 방지).
  await page.route(/googlesyndication/, (route) => route.fulfill({ contentType: "text/javascript", body: "" }));
  const requests = () => page.evaluate(() => window.adsbygoogle?.length ?? 0);

  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/ko");
  await expect(page.locator("head script[src*='adsbygoogle.js']")).toHaveCount(1);
  await expect(page.locator(".ad-rail").first()).toBeHidden();
  expect(await requests()).toBe(0);

  await page.setViewportSize({ width: 1650, height: 900 });
  await expect.poll(requests).toBe(2);
  const shell = (await page.locator(".topbar-inner").boundingBox())!;
  const left = (await page.locator(".ad-rail-left").boundingBox())!;
  const right = (await page.locator(".ad-rail-right").boundingBox())!;
  expect(left.x).toBeGreaterThanOrEqual(0);
  expect(left.x + left.width).toBeLessThan(shell.x);
  expect(right.x).toBeGreaterThan(shell.x + shell.width);
  expect(right.x + right.width).toBeLessThanOrEqual(1650);

  await page.getByRole("navigation", { name: "나라 선택" }).getByRole("link", { name: "한국" }).click();
  await expect(page).toHaveURL(/\/ko\/korea$/);
  expect(await requests()).toBe(2);
});

test("ads.txt", async ({ request }) => {
  const response = await request.get("/ads.txt");
  expect(response.status()).toBe(200);
  expect(await response.text()).toContain(process.env.NEXT_PUBLIC_ADSENSE_CLIENT!.replace("ca-", ""));
});
