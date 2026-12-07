import { lang } from "next/root-params";
import { defaultLang, getMessages, isLang } from ".";

// 서버 컴포넌트용: 주소의 /[lang] 값으로 사전을 고른다.
export async function serverMessages() {
  const value = await lang();
  return getMessages(value && isLang(value) ? value : defaultLang);
}
