import { serverMessages } from "@/messages/server";

export default async function NotFound() {
  const messages = await serverMessages();
  return <main className="shell page"><h1>{messages.gameNotFound}</h1></main>;
}
