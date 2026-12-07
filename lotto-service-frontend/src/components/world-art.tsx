import type { CountryKey } from "@/settings";

// 나라마다 다른 행성 그림. 장식이므로 스크린 리더에서 숨긴다.
export default function WorldArt({ country }: { country: CountryKey }) {
  return (
    <svg className="world-art" viewBox="0 0 400 240" aria-hidden="true" focusable="false">
      {country === "japan" && (
        <>
          <circle cx="300" cy="250" r="150" className="art-fill" />
          <circle cx="300" cy="250" r="176" className="art-line" />
          <circle cx="300" cy="250" r="204" className="art-line art-faint" />
          <circle cx="92" cy="58" r="10" className="art-fill art-faint" />
        </>
      )}
      {country === "usa" && (
        <>
          <ellipse cx="270" cy="120" rx="150" ry="34" className="art-line" transform="rotate(-14 270 120)" />
          <circle cx="270" cy="120" r="70" className="art-fill" />
          <path d="M 122 150 A 150 34 -14 0 0 418 90" className="art-line" transform="rotate(-14 270 120)" />
          <line x1="40" y1="40" x2="140" y2="40" className="art-line art-faint" />
          <line x1="40" y1="56" x2="120" y2="56" className="art-line art-faint" />
          <line x1="40" y1="72" x2="100" y2="72" className="art-line art-faint" />
        </>
      )}
      {country === "korea" && (
        <>
          <ellipse cx="270" cy="120" rx="120" ry="60" className="art-line" transform="rotate(-25 270 120)" />
          <ellipse cx="270" cy="120" rx="120" ry="60" className="art-line art-alt" transform="rotate(25 270 120)" />
          <circle cx="270" cy="120" r="44" className="art-fill" />
          <circle cx="166" cy="72" r="8" className="art-fill art-alt-fill" />
          <circle cx="374" cy="168" r="8" className="art-fill" />
        </>
      )}
      {country === "australia" && (
        <>
          <polyline points="250,30 262,110 250,200 205,105 262,110 320,95" className="art-line art-faint" />
          <circle cx="250" cy="30" r="7" className="art-fill" />
          <circle cx="320" cy="95" r="6" className="art-fill" />
          <circle cx="250" cy="200" r="9" className="art-fill" />
          <circle cx="205" cy="105" r="6" className="art-fill" />
          <circle cx="262" cy="110" r="3.5" className="art-fill" />
          <circle cx="92" cy="180" r="56" className="art-fill art-faint" />
        </>
      )}
    </svg>
  );
}
