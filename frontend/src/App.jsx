import { useCallback, useEffect, useState } from 'react';
import { listDocuments } from './api.js';
import UploadForm from './components/UploadForm.jsx';
import DocumentList from './components/DocumentList.jsx';
import ReportView from './components/ReportView.jsx';

export default function App() {
  const [documents, setDocuments] = useState([]);
  const [selectedId, setSelectedId] = useState(() => {
    const id = new URLSearchParams(window.location.search).get('report');
    return id ? Number(id) : null;
  });
  const [error, setError] = useState(null);

  const refresh = useCallback(() => {
    listDocuments()
      .then((docs) => {
        setDocuments(docs);
        setError(null);
      })
      .catch((e) => setError(e.message));
  }, []);

  useEffect(refresh, [refresh]);

  // Poll while any document is still being checked.
  const busy = documents.some((d) => d.status === 'PENDING' || d.status === 'PROCESSING');
  useEffect(() => {
    if (!busy) return undefined;
    const timer = setInterval(refresh, 1500);
    return () => clearInterval(timer);
  }, [busy, refresh]);

  const open = (id) => {
    setSelectedId(id);
    const url = id ? `?report=${id}` : window.location.pathname;
    window.history.pushState(null, '', url);
  };

  const selected = documents.find((d) => d.id === selectedId);

  return (
    <div className="app">
      <header className="topbar">
        <h1 onClick={() => open(null)}>Plagiarism Checker</h1>
        <span className="tagline">English essays · local corpus · v0.1</span>
      </header>
      {error && <div className="error">Cannot reach the backend: {error}</div>}
      {selectedId ? (
        <ReportView
          documentId={selectedId}
          status={selected?.status}
          onBack={() => open(null)}
        />
      ) : (
        <main className="home">
          <UploadForm onCreated={refresh} />
          <DocumentList documents={documents} onOpen={open} onChanged={refresh} />
        </main>
      )}
    </div>
  );
}
