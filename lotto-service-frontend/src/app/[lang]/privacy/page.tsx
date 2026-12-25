import type { Metadata } from "next";
import { serverMessages } from "@/messages/server";
import { alternates } from "@/seo";

export async function generateMetadata(): Promise<Metadata> {
  const { lang, privacy } = await serverMessages();
  return { title: privacy.title, description: privacy.intro, alternates: alternates(lang, "/privacy") };
}

// 개인정보처리방침 (U-20). 수집 · 보관 방식이 바뀌면 messages의 privacy 문구와 시행일을 같이 고친다.
export default async function PrivacyPage() {
  const { privacy } = await serverMessages();
  return (
    <main className="shell page text-page">
      <h1>{privacy.title}</h1>
      <p>{privacy.intro}</p>
      {privacy.sections.map(({ title, body }) => (
        <section key={title}>
          <h2>{title}</h2>
          <ul>{body.map((line) => <li key={line}>{line}</li>)}</ul>
        </section>
      ))}
      <ul className="links">
        {privacy.links.map(({ label, url }) => (
          <li key={url}><a href={url} target="_blank" rel="noopener noreferrer">{label}</a></li>
        ))}
      </ul>
      <p className="meta">{privacy.effective}</p>
    </main>
  );
}
