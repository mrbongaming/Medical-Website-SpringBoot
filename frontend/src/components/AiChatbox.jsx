import { useEffect, useRef, useState } from 'react';
import { FiAlertTriangle, FiMessageCircle, FiSend, FiX } from 'react-icons/fi';
import { chatApi } from '../api/client';
import { useHospital } from '../state/context';

const LEGAL_NOTICE =
  'AI không được phép chẩn đoán bệnh hoặc thay thế bác sĩ. Theo pháp luật Việt Nam, việc khám, chẩn đoán, chỉ định điều trị và kê đơn phải do người hành nghề có giấy phép thực hiện.';

function welcomeMessage() {
  return {
    id: 'welcome',
    role: 'assistant',
    content:
      'Xin chào! Mình có thể giúp bạn tìm cơ sở, chuyên khoa, bác sĩ, gói khám và hướng dẫn đặt lịch trong hệ thống An Tâm.',
  };
}

function messageId() {
  return `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

export function AiChatbox() {
  const { user } = useHospital();
  return user ? <Chatbox key={user.id} /> : null;
}

function Chatbox() {
  const [open, setOpen] = useState(false);
  const [input, setInput] = useState('');
  const [messages, setMessages] = useState([welcomeMessage()]);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const endRef = useRef(null);

  useEffect(() => {
    if (open) endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, open, sending]);

  async function send(event) {
    event.preventDefault();
    const question = input.trim();
    if (!question || sending) return;

    const history = messages
      .filter((message) => message.id !== 'welcome')
      .slice(-8)
      .map(({ role, content }) => ({ role, content }));
    setMessages((current) => [...current, { id: messageId(), role: 'user', content: question }]);
    setInput('');
    setError('');
    setSending(true);
    try {
      const response = await chatApi.send(question, history);
      setMessages((current) => [
        ...current,
        { id: messageId(), role: 'assistant', content: response.message },
      ]);
    } catch (caught) {
      setError(caught.message);
    } finally {
      setSending(false);
    }
  }

  function handleKeyDown(event) {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      event.currentTarget.form?.requestSubmit();
    }
  }

  return (
    <>
      {open && (
        <section
          aria-label="Trợ lý AI An Tâm"
          className="fixed bottom-22 right-3 z-[70] flex h-[min(620px,calc(100vh-7rem))] w-[min(390px,calc(100vw-1.5rem))] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl sm:right-5"
        >
          <header className="flex items-center justify-between bg-brand-900 px-4 py-3 text-white">
            <div>
              <h2 className="font-bold">Trợ lý AI An Tâm</h2>
              <p className="text-xs text-sky-100">Chỉ hỗ trợ thông tin trong hệ thống</p>
            </div>
            <button
              type="button"
              className="grid size-10 place-items-center rounded-xl text-xl hover:bg-white/10"
              onClick={() => setOpen(false)}
              aria-label="Đóng trợ lý AI"
            >
              <FiX />
            </button>
          </header>

          <div className="flex gap-2 border-b border-amber-200 bg-amber-50 px-3 py-2.5 text-xs leading-5 text-amber-950">
            <FiAlertTriangle className="mt-0.5 shrink-0 text-base" aria-hidden="true" />
            <p>{LEGAL_NOTICE}</p>
          </div>

          <div className="flex-1 space-y-3 overflow-y-auto bg-slate-50 p-3" aria-live="polite">
            {messages.map((message) => (
              <div
                key={message.id}
                className={`flex ${message.role === 'user' ? 'justify-end' : 'justify-start'}`}
              >
                <p
                  className={`max-w-[88%] whitespace-pre-wrap rounded-2xl px-3 py-2 text-sm leading-6 shadow-sm ${
                    message.role === 'user'
                      ? 'rounded-br-md bg-sky-600 text-white'
                      : 'rounded-bl-md border border-slate-200 bg-white text-slate-700'
                  }`}
                >
                  {message.content}
                </p>
              </div>
            ))}
            {sending && (
              <p className="w-fit rounded-2xl rounded-bl-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-500">
                Đang tìm trong hệ thống…
              </p>
            )}
            {error && (
              <p
                className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-800"
                role="alert"
              >
                {error}
              </p>
            )}
            <div ref={endRef} />
          </div>

          <form className="border-t border-slate-200 bg-white p-3" onSubmit={send}>
            <div className="flex items-end gap-2">
              <textarea
                value={input}
                onChange={(event) => setInput(event.target.value)}
                onKeyDown={handleKeyDown}
                maxLength="600"
                rows="2"
                disabled={sending}
                placeholder="Ví dụ: Tôi bị bệnh tim thì khám ở đâu?"
                aria-label="Nhập câu hỏi cho trợ lý AI"
                className="min-h-12 flex-1 resize-none rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-sky-500 focus:ring-2 focus:ring-sky-100"
              />
              <button
                type="submit"
                disabled={sending || !input.trim()}
                className="grid size-12 shrink-0 place-items-center rounded-xl bg-sky-600 text-lg text-white hover:bg-sky-700 disabled:cursor-not-allowed disabled:opacity-50"
                aria-label="Gửi câu hỏi"
              >
                <FiSend />
              </button>
            </div>
            <p className="mt-2 text-[11px] text-slate-500">
              Không nhập CCCD, thông tin thanh toán hoặc dữ liệu sức khỏe không cần thiết.
            </p>
          </form>
        </section>
      )}

      <button
        type="button"
        onClick={() => setOpen((current) => !current)}
        className="fixed bottom-5 right-3 z-[70] inline-flex min-h-13 items-center gap-2 rounded-full bg-brand-900 px-4 py-3 font-semibold text-white shadow-xl transition hover:bg-sky-700 focus:outline-none focus:ring-4 focus:ring-sky-200 sm:right-5"
        aria-label={open ? 'Đóng trợ lý AI' : 'Mở trợ lý AI'}
        aria-expanded={open}
      >
        {open ? <FiX className="text-xl" /> : <FiMessageCircle className="text-xl" />}
        <span>Hỏi AI</span>
      </button>
    </>
  );
}
