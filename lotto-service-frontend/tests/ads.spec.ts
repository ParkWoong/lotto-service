import { expect, test } from "@playwright/test";

// NEXT_PUBLIC_ADSENSE_CLIENT · NEXT_PUBLIC_ADSENSE_SLOT을 넣고 빌드한 서버에서만 확인한다.
test.skip(!process.env.NEXT_PUBLIC_ADSENSE_SLOT, "광고 설정 없음");

test("좁은 화면은 아래 하나, 넓은 화면은 좌우까지 한 번씩 요청", async ({ page }) => {
  // 실제 광고는 부르지 않는다 (테스트 노출 방지).
  await page.route(/googlesyndication/, (route) => route.fulfill({ contentType: "text/javascript", body: "" }));
  const requests = () => page.evaluate(() => window.adsbygoogle?.length ?? 0);

  await page.setViewportSize({ width: 1279, height: 900 });
  await page.goto("/ko");
  await expect(page.locator("head script[src*='adsbygoogle.js']")).toHaveCount(1);
  await expect(page.locator(".ad-rail").first()).toBeHidden();
  await expect.poll(requests).toBe(1);

  await page.setViewportSize({ width: 1280, height: 900 });
  await expect.poll(requests).toBe(3);
  const shell = (await page.locator(".topbar-inner").boundingBox())!;
  const left = (await page.locator(".ad-rail-left").boundingBox())!;
  const right = (await page.locator(".ad-rail-right").boundingBox())!;
  expect(left.x).toBeGreaterThanOrEqual(0);
  expect(left.x + left.width).toBeLessThan(shell.x);
  expect(right.x).toBeGreaterThan(shell.x + shell.width);
  expect(right.x + right.width).toBeLessThanOrEqual(1280);

  await page.getByRole("navigation", { name: "나라 선택" }).getByRole("link", { name: "한국" }).click();
  await expect(page).toHaveURL(/\/ko\/korea$/);
  expect(await requests()).toBe(3);
});

for (const path of ["/ko", "/ja", "/en", "/ko/korea", "/ja/japan", "/en/usa", "/en/australia"]) {
  test(`${path} 오른쪽 광고만 스크롤을 따라오고 본문 · 헤더 · 푸터를 가리지 않음`, async ({ page }) => {
    await page.route(/googlesyndication/, (route) => route.fulfill({ contentType: "text/javascript", body: "" }));
    await page.setViewportSize({ width: 1280, height: 760 });
    await page.goto(path);
    await expect(page.locator(".panel").first()).toBeVisible();
    for (const side of ["left", "right"]) {
      const rail = page.locator(`.ad-rail-${side}`);
      await page.evaluate(() => window.scrollTo(0, 0));
      const before = (await rail.boundingBox())!;
      await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight));
      expect(await page.evaluate(() => window.scrollY)).toBeGreaterThan(0);
      const after = (await rail.boundingBox())!;
      if (side === "right") {
        expect(after.y).toBe(before.y);
        expect(after.y + after.height).toBeLessThanOrEqual((await page.locator(".site-footer").boundingBox())!.y);
      } else {
        expect(after.y).toBeLessThan(before.y);
      }
      const header = (await page.locator(".topbar").boundingBox())!;
      expect(before.y).toBeGreaterThanOrEqual(header.height);
      const shell = (await page.locator("main .shell.page").boundingBox())!;
      expect(side === "left" ? before.x + before.width <= shell.x : before.x >= shell.x + shell.width).toBe(true);
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0);
  });
}

for (const [width, size] of [[360, { width: 320, height: 100 }], [1280, { width: 728, height: 90 }]] as const) {
  test(`${width}px 맨 아래 광고는 본문과 푸터 사이`, async ({ page }) => {
    await page.route(/googlesyndication/, (route) => route.fulfill({ contentType: "text/javascript", body: "" }));
    await page.setViewportSize({ width, height: 800 });
    await page.goto("/ko/korea");
    await expect(page.locator(".panel").first()).toBeVisible();
    const ad = (await page.locator(".ad-bottom").boundingBox())!;
    const main = (await page.locator("main").boundingBox())!;
    expect(ad).toMatchObject(size);
    expect(ad.y).toBeGreaterThanOrEqual(main.y + main.height);
    expect(ad.y + ad.height).toBeLessThan((await page.locator(".site-footer").boundingBox())!.y);
    expect(await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(0);
  });
}

test("채팅 페이지에는 맨 아래 광고 없음", async ({ page }) => {
  await page.route(/googlesyndication/, (route) => route.fulfill({ contentType: "text/javascript", body: "" }));
  await page.goto("/ko/chat");
  await expect(page.locator(".chat-page")).toBeVisible();
  await expect(page.locator(".ad-bottom")).toBeHidden();
});

test("ads.txt", async ({ request }) => {
  const response = await request.get("/ads.txt");
  expect(response.status()).toBe(200);
  expect(await response.text()).toContain(process.env.NEXT_PUBLIC_ADSENSE_CLIENT!.replace("ca-", ""));
});
