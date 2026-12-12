import { useEffect, useRef, useState } from 'react';
import { Bot, MessageCircle, Send, Sparkles, Trash2, X } from 'lucide-react';

const greeting = 'Hello! Welcome to CampusFlow AI Assistant. How can I help you today?';
const suggestions = [
  'Give me an overall college summary.',
  'Show students below 75% attendance.',
  'Which students have pending fees?',
  'Show the top 10 performing students.',
  'Generate an academic performance report.',
];

export default function ChatbotWidget({ request }) {
  const [open, setOpen] = useState(false);
  const [input, setInput] = useState('');
  const [busy, setBusy] = useState(false);
  const [messages, setMessages] = useState([
    { role: 'assistant', content: greeting },
  ]);
  const endRef = useRef(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages, busy, open]);

  async function sendMessage(value = input) {
    const message = value.trim();
    if (!message || busy) return;

    setInput('');
    setMessages((current) => [...current, { role: 'user', content: message }]);
    setBusy(true);
    try {
      const response = await request('/api/admin/chatbot', {
        method: 'POST',
        body: JSON.stringify({ message }),
      });
      setMessages((current) => [...current, {
        role: 'assistant',
        content: response.reply,
        data: response.data || [],
        type: response.type,
      }]);
    } catch (error) {
      setMessages((current) => [...current, {
        role: 'assistant',
        content: error.message || 'The assistant could not complete that request. Please try again.',
        error: true,
      }]);
    } finally {
      setBusy(false);
    }
  }

  function clearConversation() {
    setMessages([{ role: 'assistant', content: greeting }]);
    setInput('');
  }

  return (
    <div className="chatbot">
      {open && (
        <section className="chat-window" aria-label="CampusFlow AI Assistant">
          <header className="chat-header">
            <div className="chat-brand-icon"><Sparkles size={18} /></div>
            <div className="chat-brand">
              <strong>CampusFlow Assistant</strong>
              <span>Admin workspace</span>
            </div>
            <button className="chat-icon-button" onClick={clearConversation} title="Clear conversation" aria-label="Clear conversation">
              <Trash2 size={16} />
            </button>
            <button className="chat-icon-button" onClick={() => setOpen(false)} title="Close chat" aria-label="Close chat">
              <X size={18} />
            </button>
          </header>

          <div className="chat-messages" aria-live="polite">
            {messages.map((message, index) => (
              <div className={`chat-message-row ${message.role}`} key={`${index}-${message.role}`}>
                {message.role === 'assistant' && <span className="chat-avatar"><Bot size={16} /></span>}
                <div className={`chat-bubble ${message.error ? 'chat-error' : ''}`}>
                  <p>{message.content}</p>
                  {message.data?.length > 0 && <ChatResults rows={message.data} />}
                  {message.role === 'assistant' && index === 0 && (
                    <div className="chat-suggestions">
                      {suggestions.map((suggestion) => (
                        <button key={suggestion} onClick={() => sendMessage(suggestion)} disabled={busy}>
                          {suggestion}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            ))}
            {busy && (
              <div className="chat-message-row assistant">
                <span className="chat-avatar"><Bot size={16} /></span>
                <div className="chat-bubble chat-typing" role="status" aria-label="Assistant is responding">
                  <i /><i /><i />
                </div>
              </div>
            )}
            <div ref={endRef} />
          </div>

          <form
            className="chat-compose"
            onSubmit={(event) => {
              event.preventDefault();
              sendMessage();
            }}
          >
            <textarea
              value={input}
              onChange={(event) => setInput(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter' && !event.shiftKey) {
                  event.preventDefault();
                  sendMessage();
                }
              }}
              placeholder="Ask about students, attendance, marks..."
              aria-label="Message the CampusFlow assistant"
              maxLength={2000}
              rows={1}
              disabled={busy}
            />
            <button type="submit" className="chat-send" aria-label="Send message" disabled={busy || !input.trim()}>
              <Send size={17} />
            </button>
          </form>
          <div className="chat-privacy-note">AI text is explanatory; result rows come from verified records.</div>
        </section>
      )}
      <button
        className={`chat-launcher ${open ? 'active' : ''}`}
        onClick={() => setOpen((current) => !current)}
        aria-label={open ? 'Close AI assistant' : 'Open AI assistant'}
        aria-expanded={open}
      >
        {open ? <X size={22} /> : <MessageCircle size={22} />}
        {!open && <span>AI Assistant</span>}
      </button>
    </div>
  );
}

function ChatResults({ rows }) {
  const columns = Object.keys(rows[0] || {});
  if (!columns.length) return null;

  return (
    <div className="chat-results">
      <div className="chat-results-scroll">
        <table>
          <thead>
            <tr>{columns.map((column) => <th key={column}>{column.replace(/([A-Z])/g, ' $1')}</th>)}</tr>
          </thead>
          <tbody>
            {rows.map((row, index) => (
              <tr key={row.studentId || row.department || row.title || index}>
                {columns.map((column) => (
                  <td key={column}>
                    {typeof row[column] === 'number' && column.toLowerCase().includes('percentage')
                      ? `${row[column].toFixed(1)}%`
                      : row[column] == null ? '—' : String(row[column])}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
