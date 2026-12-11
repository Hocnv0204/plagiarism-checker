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

export function createDocument({ file, text, title, check, addToCorpus }) {
  const form = new FormData();
  if (file) form.append('file', file);
  if (text) form.append('text', text);
  if (title) form.append('title', title);
  form.append('check', String(check));
  form.append('addToCorpus', String(addToCorpus));
  return fetch('/api/documents', { method: 'POST', body: form }).then(handle);
}

export function getReport(id, { excludeQuotes, excludeReferences, minWords }) {
  const params = new URLSearchParams({
    excludeQuotes: String(excludeQuotes),
    excludeReferences: String(excludeReferences),
    minWords: String(minWords),
  });
  return fetch(`/api/documents/${id}/report?${params}`).then(handle);
}

export function deleteDocument(id) {
  return fetch(`/api/documents/${id}`, { method: 'DELETE' }).then(handle);
}
