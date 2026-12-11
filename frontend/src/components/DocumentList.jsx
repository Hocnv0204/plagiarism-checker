import { deleteDocument } from '../api.js';

function SimilarityBadge({ doc }) {
  if (doc.status === 'FAILED') return <span className="badge failed" title={doc.errorMessage}>Failed</span>;
  if (doc.status !== 'DONE') return <span className="badge pending">Checking…</span>;
  if (!doc.checkRequested) return <span className="badge neutral">Corpus only</span>;
  const pct = doc.similarityPercent ?? 0;
  const level = pct >= 40 ? 'high' : pct >= 15 ? 'medium' : 'low';
  return <span className={`badge ${level}`}>{pct.toFixed(0)}%</span>;
}

export default function DocumentList({ documents, onOpen, onChanged }) {
  const remove = async (doc) => {
    if (window.confirm(`Delete "${doc.title}" and remove it from the corpus?`)) {
      await deleteDocument(doc.id);
      onChanged();
    }
  };

  return (
    <section className="card documents">
      <h2>Documents</h2>
      {documents.length === 0 ? (
        <p className="muted">Nothing yet. Add a few essays to the corpus, then check a new one.</p>
      ) : (
        <table>
          <thead>
            <tr>
              <th>Title</th>
              <th>Words</th>
              <th>In corpus</th>
              <th>Similarity</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {documents.map((doc) => (
              <tr key={doc.id}>
                <td>
                  {doc.status === 'DONE' && doc.checkRequested ? (
                    <button className="link" onClick={() => onOpen(doc.id)}>{doc.title}</button>
                  ) : (
                    doc.title
                  )}
                  {doc.webSearch && <span className="tag" title="Checked against web pages too">web</span>}
                  {doc.hasPrompt && <span className="tag" title="Assignment prompt given">prompt</span>}
                </td>
                <td>{doc.wordCount || '–'}</td>
                <td>{doc.inCorpus ? 'Yes' : 'No'}</td>
                <td><SimilarityBadge doc={doc} /></td>
                <td>
                  <button className="link danger" onClick={() => remove(doc)}>Delete</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  );
}
