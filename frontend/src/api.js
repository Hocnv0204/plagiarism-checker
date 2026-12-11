async function handle(res) {
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body.message) message = body.message;
    } catch {
      // not JSON
    }
    throw new Error(message);
  }
  return res.status === 204 ? null : res.json();
}

export function listDocuments() {
  return fetch('/api/documents?limit=100').then(handle);
}

export function createDocument({ file, text, title, check, addToCorpus, prompt, webSearch }) {
  const form = new FormData();
  if (file) form.append('file', file);
  if (text) form.append('text', text);
  if (title) form.append('title', title);
  form.append('check', String(check));
  form.append('addToCorpus', String(addToCorpus));
  if (prompt && prompt.trim()) form.append('prompt', prompt);
  form.append('webSearch', String(!!webSearch));
  return fetch('/api/documents', { method: 'POST', body: form }).then(handle);
}

function reportParams({ excludeQuotes, excludeReferences, excludePrompt, minWords }) {
  return new URLSearchParams({
    excludeQuotes: String(excludeQuotes),
    excludeReferences: String(excludeReferences),
    excludePrompt: String(excludePrompt),
    minWords: String(minWords),
  });
}

export function getReport(id, filters) {
  return fetch(`/api/documents/${id}/report?${reportParams(filters)}`).then(handle);
}

// Same filters as the on-screen report, so the PDF matches what the teacher sees.
export function reportPdfUrl(id, filters) {
  return `/api/documents/${id}/report.pdf?${reportParams(filters)}`;
}

export function deleteDocument(id) {
  return fetch(`/api/documents/${id}`, { method: 'DELETE' }).then(handle);
}
