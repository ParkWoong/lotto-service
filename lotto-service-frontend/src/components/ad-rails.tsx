"use client";

import { useEffect, useRef } from "react";
import { adClient, adRailSlot } from "@/settings";

declare global {
  interface Window { adsbygoogle?: object[] }
}

// 본문(1280px) 바깥 좌우 광고 (A§10). 자리가 없는 폭에서는 CSS로 숨기고 광고도 요청하지 않는다.
export default function AdRails({ label }: { label: string }) {
  return (
    <>
      <AdRail side="left" label={label} />
      <AdRail side="right" label={label} />
    </>
  );
}

function AdRail({ side, label }: { side: "left" | "right"; label: string }) {
  const ref = useRef<HTMLModElement>(null);
  const requested = useRef(false);

  useEffect(() => {
    const ad = ref.current;
    if (!ad) {
      return;
    }
    // 숨은 칸에 요청하면 AdSense가 오류를 낸다. 창을 넓혀 보이게 되면 그때 한 번만 요청한다.
    const observer = new ResizeObserver(() => {
      if (requested.current || ad.offsetWidth === 0) {
        return;
      }
      requested.current = true;
      (window.adsbygoogle ??= []).push({});
      observer.disconnect();
    });
    observer.observe(ad);
    return () => observer.disconnect();
  }, []);

  return (
    <aside className={`ad-rail ad-rail-${side}`} aria-label={label}>
      <ins ref={ref} className="adsbygoogle" data-ad-client={adClient} data-ad-slot={adRailSlot} />
    </aside>
  );
}
