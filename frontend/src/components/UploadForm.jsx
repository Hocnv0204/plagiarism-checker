import { useState } from 'react';
import { createDocument } from '../api.js';

export default function UploadForm({ onCreated }) {
  const [mode, setMode] = useState('file');
  const [file, setFile] = useState(null);
  const [text, setText] = useState('');
  const [title, setTitle] = useState('');
  const [check, setCheck] = useState(true);
  const [addToCorpus, setAddToCorpus] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState(null);

  const submit = async (event) => {
    event.preventDefault();
    setSending(true);
    setError(null);
    try {
      await createDocument({
        file: mode === 'file' ? file : null,
        text: mode === 'text' ? text : null,
        title,
        check,
        addToCorpus,
      });
      setFile(null);
      setText('');
      setTitle('');
      event.target.reset();
      onCreated();
    } catch (e) {
      setError(e.message);
    } finally {
      setSending(false);
    }
  };

  const ready = mode === 'file' ? !!file : text.trim().length > 0;

  return (
    <form className="card upload" onSubmit={submit}>
      <h2>Check a document</h2>
      <div className="tabs">
        <button type="button" className={mode === 'file' ? 'active' : ''} onClick={() => setMode('file')}>
          Upload file
        </button>
        <button type="button" className={mode === 'text' ? 'active' : ''} onClick={() => setMode('text')}>
          Paste text
        </button>
      </div>
      {mode === 'file' ? (
        <label className="field">
          <span>PDF, DOCX, ODT or TXT (up to 20 MB)</span>
          <input type="file" accept=".pdf,.doc,.docx,.odt,.txt,.rtf" onChange={(e) => setFile(e.target.files[0] || null)} />
        </label>
      ) : (
        <label className="field">
          <span>Essay text</span>
          <textarea rows={8} value={text} onChange={(e) => setText(e.target.value)} placeholder="Paste the essay here" />
        </label>
      )}
      <label className="field">
        <span>Title (optional)</span>
        <input type="text" value={title} onChange={(e) => setTitle(e.target.value)} />
      </label>
      <label className="check">
        <input type="checkbox" checked={check} onChange={(e) => setCheck(e.target.checked)} />
        Check it against the corpus
      </label>
      <label className="check">
        <input type="checkbox" checked={addToCorpus} onChange={(e) => setAddToCorpus(e.target.checked)} />
        Add it to the corpus, so later documents are compared with it
      </label>
      {error && <div className="error">{error}</div>}
      <button className="primary" type="submit" disabled={!ready || sending || (!check && !addToCorpus)}>
        {sending ? 'Sending…' : check ? 'Check' : 'Add to corpus'}
      </button>
    </form>
  );
}
