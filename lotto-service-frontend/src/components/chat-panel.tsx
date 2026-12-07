"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import type { ChatEvent, ChatMessage, ChatSend } from "@/api-contract";
import { useMessages } from "@/messages/client";
import { chatLimits, chatUrl } from "@/settings";

const nicknameKey = "chat-nickname";

export default function ChatPanel() {
  const messages = useMessages();
  const socket = useRef<WebSocket | null>(null);
  const nicknameInput = useRef<HTMLInputElement>(null);
  const [attempt, setAttempt] = useState(0);
  const [status, setStatus] = useState<"connecting" | "connected" | "disconnected">("connecting");
  const [history, setHistory] = useState<ChatMessage[]>([]);
  const [text, setText] = useState("");
  // 문구 대신 사전 키를 두어, 연결 효과가 언어 사전에 의존하지 않게 한다.
  const [error, setError] = useState<"" | "chatInvalid" | "chatReceiveFailed" | "chatRejected" | "chatSendFailed">("");

  useEffect(() => {
    try {
      if (nicknameInput.current) {
        nicknameInput.current.value = sessionStorage.getItem(nicknameKey) ?? "";
      }
    } catch {
      // 채팅 입력은 브라우저 저장소를 사용할 수 없어도 동작한다.
    }
  }, []);

  useEffect(() => {
    let connection: WebSocket | undefined;
    const start = window.setTimeout(() => {
      try {
        connection = new WebSocket(chatUrl(window.location));
      } catch {
        setStatus("disconnected");
        return;
      }

      socket.current = connection;
      connection.onopen = () => setStatus("connected");
      connection.onclose = () => setStatus("disconnected");
      connection.onmessage = ({ data }) => {
        try {
          const event: ChatEvent = JSON.parse(data);
          switch (event.type) {
            case "HISTORY":
              setHistory(event.messages);
              break;
            case "MESSAGE":
              setHistory((previous) => [...previous, event]);
              break;
            case "DELETED":
              setHistory((previous) => previous.filter(({ id }) => id !== event.id));
              break;
            case "ERROR":
              setError("chatRejected");
              break;
          }
        } catch {
          setError("chatReceiveFailed");
        }
      };
    }, 0);

    return () => {
      window.clearTimeout(start);
      if (connection) {
        connection.onopen = null;
        connection.onclose = null;
        connection.onmessage = null;
        socket.current = null;
        connection.close();
      }
    };
  }, [attempt]);

  function reconnect() {
    setStatus("connecting");
    setError("");
    setAttempt((previous) => previous + 1);
  }

  function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const connection = socket.current;
    if (connection?.readyState !== WebSocket.OPEN) {
      setStatus("disconnected");
      return;
    }

    const nickname = nicknameInput.current?.value.trim() ?? "";
    const body = text.trim();
    if (!nickname || Array.from(nickname).length > chatLimits.nickname
      || !body || Array.from(body).length > chatLimits.message) {
      setError("chatInvalid");
      return;
    }

    const payload: ChatSend = { type: "SEND", nickname, text: body };
    try {
      connection.send(JSON.stringify(payload));
      setText("");
      setError("");
    } catch {
      setError("chatSendFailed");
    }
  }

  return (
    <section className="panel chat" aria-labelledby="chat-heading">
      <div className="chat-head">
      <h2 id="chat-heading">{messages.chat}</h2>
      <p className="meta chat-status" role="status" data-status={status}>
        {{
          connecting: messages.chatConnecting,
          connected: messages.chatConnected,
          disconnected: messages.chatDisconnected,
        }[status]}
      </p>
      {status === "disconnected" && (
        <button className="button button-small" type="button" onClick={reconnect}>{messages.chatReconnect}</button>
      )}
      </div>
      <div className="chat-log" role="log" aria-label={messages.chat}>
        {history.length === 0 && <p className="state">{messages.chatEmpty}</p>}
        <ul>
          {history.map(({ id, nickname, text }) => (
            <li key={id}><strong>{nickname}</strong>{" "}{text}</li>
          ))}
        </ul>
      </div>
      <form className="chat-form" onSubmit={send}>
        <p>
          <label className="field">
            {messages.chatNickname}{" "}
            <input
              ref={nicknameInput}
              required
              autoComplete="off"
              onChange={(event) => {
                try {
                  sessionStorage.setItem(nicknameKey, event.target.value);
                } catch {
                  // 현재 입력값은 브라우저 저장소 없이도 보낼 수 있다.
                }
              }}
            />
          </label>
        </p>
        <p>
          <label className="field">
            {messages.chatMessage}{" "}
            <textarea required value={text} onChange={(event) => setText(event.target.value)} />
          </label>
        </p>
        <button className="button button-primary" type="submit" disabled={status !== "connected"}>{messages.chatSend}</button>
      </form>
      {error && <p className="alert" role="alert">{messages[error]}</p>}
    </section>
  );
}
