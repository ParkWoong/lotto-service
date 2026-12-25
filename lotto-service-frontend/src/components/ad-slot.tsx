"use client";

import { useEffect, useRef } from "react";
import { adClient, adSlot } from "@/settings";

declare global {
  interface Window { adsbygoogle?: object[] }
}

// 광고 한 칸 (A§10). 위치와 크기는 className의 CSS가 정한다. 숨긴 칸은 광고도 요청하지 않는다.
export default function AdSlot({ className, label }: { className: string; label: string }) {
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
    <aside className={className} aria-label={label}>
      <ins ref={ref} className="adsbygoogle" data-ad-client={adClient} data-ad-slot={adSlot} />
    </aside>
  );
}
