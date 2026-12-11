import { useEffect, useMemo, useState } from 'react';
import { getReport, reportPdfUrl } from '../api.js';
import { sourceColor } from '../colors.js';

const TYPE_LABEL = { VERBATIM: 'Verbatim', MINOR_EDIT: 'Lightly edited', PARAPHRASE: 'Paraphrased' };
const SOURCE_KIND = { WEB: 'Web page', WIKIPEDIA: 'Wikipedia', SUBMISSION: 'Submitted document' };

// Verbatim: solid tint. Lightly edited: lighter tint with a dashed underline. Paraphrase: no fill, dotted underline.
function markStyle(type, color, dimmed) {
  if (dimmed) return { background: 'transparent', borderBottom: `2px solid ${color.solid}` };
  if (type === 'PARAPHRASE') return { background: 'transparent', borderBottom: `2px dotted ${color.solid}`, fontStyle: 'italic' };
  if (type === 'MINOR_EDIT') return { background: `${color.tint}99`, borderBottom: `2px dashed ${color.solid}` };
  return { background: color.tint, borderBottom: `2px solid ${color.solid}` };
}

function HighlightedText({ text, highlights, activeRank }) {
  const segments = useMemo(() => {
    const parts = [];
    let pos = 0;
    [...highlights].sort((a, b) => a.start - b.start).forEach((h, i) => {
      if (h.start > pos) parts.push({ key: `t${i}`, text: text.slice(pos, h.start) });
      parts.push({ key: `h${i}`, text: text.slice(h.start, h.end), highlight: h });
      pos = h.end;
    });
    if (pos < text.length) parts.push({ key: 'end', text: text.slice(pos) });
    return parts;
  }, [text, highlights]);

  return (
    <div className="essay">
      {segments.map((s) => {
        if (!s.highlight) return <span key={s.key}>{s.text}</span>;
        const color = sourceColor(s.highlight.sourceRank);
        const dimmed = activeRank && activeRank !== s.highlight.sourceRank;
        return (
          <mark
            key={s.key}
            style={markStyle(s.highlight.type, color, dimmed)}
            title={`Source ${s.highlight.sourceRank} · ${TYPE_LABEL[s.highlight.type]}`}
          >
            <sup style={{ background: color.solid }}>{s.highlight.sourceRank}</sup>
            {s.text}
          </mark>
        );
      })}
    </div>
  );
}

export default function ReportView({ documentId, status, onBack }) {
  const [filters, setFilters] = useState({
    excludeQuotes: false, excludeReferences: false, excludePrompt: true, minWords: 12,
  });
  const [report, setReport] = useState(null);
  const [error, setError] = useState(null);
  const [activeRank, setActiveRank] = useState(null);

  useEffect(() => {
    let cancelled = false;
    getReport(documentId, filters)
      .then((r) => !cancelled && (setReport(r), setError(null)))
      .catch((e) => !cancelled && setError(e.message));
    return () => {
      cancelled = true;
    };
  }, [documentId, filters, status]);

  if (error) return <div className="error">{error}</div>;
  if (!report) return <p className="muted">Loading report…</p>;
  if (report.status !== 'DONE') return <p className="muted">This document is still being checked…</p>;

  const activePassages = report.passages.filter((p) => p.sourceRank === activeRank);

  return (
    <main className="report">
      <div className="report-header card">
        <button className="link" onClick={onBack}>← All documents</button>
        <h2>{report.title}</h2>
        <div className="scores">
          <div className="score main">
            <strong>{report.similarityPercent.toFixed(0)}%</strong>
            <span>similarity</span>
          </div>
          <div className="score">
            <strong>{report.verbatimPercent.toFixed(0)}%</strong>
            <span><span className="key verbatim" /> verbatim</span>
          </div>
          <div className="score">
            <strong>{report.minorEditPercent.toFixed(0)}%</strong>
            <span><span className="key minor" /> lightly edited</span>
          </div>
          <div className="score">
            <strong>{report.paraphrasePercent.toFixed(0)}%</strong>
            <span><span className="key paraphrase" /> paraphrased</span>
          </div>
          <div className="score">
            <strong>{report.countedWords}</strong>
            <span>words counted</span>
          </div>
        </div>
        <div className="filters">
          <label className="check">
            <input type="checkbox" checked={filters.excludeQuotes}
              onChange={(e) => setFilters({ ...filters, excludeQuotes: e.target.checked })} />
            Exclude quotes
          </label>
          <label className="check">
            <input type="checkbox" checked={filters.excludeReferences}
              onChange={(e) => setFilters({ ...filters, excludeReferences: e.target.checked })} />
            Exclude reference list
          </label>
          {report.hasPrompt && (
            <label className="check">
              <input type="checkbox" checked={filters.excludePrompt}
                onChange={(e) => setFilters({ ...filters, excludePrompt: e.target.checked })} />
              Exclude words from the assignment prompt
            </label>
          )}
          <label className="check">
            Ignore matches shorter than
            <input type="number" min={0} max={200} value={filters.minWords}
              onChange={(e) => setFilters({ ...filters, minWords: Number(e.target.value) || 0 })} />
            words
          </label>
        </div>
        <a className="button" href={reportPdfUrl(documentId, filters)}>Download PDF</a>
        {report.notes && <p className="note">{report.notes}</p>}
        <p className="disclaimer">
          The percentage is an indicator for the teacher to review, not proof of plagiarism.
        </p>
      </div>

      <div className="report-body">
        <section className="card text-pane">
          <HighlightedText text={report.text} highlights={report.highlights} activeRank={activeRank} />
        </section>
        <aside className="card sources-pane">
          <h3>Sources</h3>
          {report.sources.length === 0 && <p className="muted">No matching sources found.</p>}
          <ol className="sources">
            {report.sources.map((s) => {
              const color = sourceColor(s.rank);
              const active = activeRank === s.rank;
              return (
                <li key={s.rank} className={active ? 'active' : ''}
                  onClick={() => setActiveRank(active ? null : s.rank)}>
                  <span className="swatch" style={{ background: color.solid }}>{s.rank}</span>
                  <span className="source-title">
                    {s.title}
                    <small className="source-kind">
                      {SOURCE_KIND[s.sourceType] || 'Source'}
                      {s.url && (
                        <>
                          {' · '}
                          <a href={s.url} target="_blank" rel="noreferrer noopener"
                            onClick={(e) => e.stopPropagation()}>{new URL(s.url).hostname}</a>
                        </>
                      )}
                    </small>
                  </span>
                  <span className="source-pct" style={{ color: color.solid }}>{s.percent.toFixed(0)}%</span>
                </li>
              );
            })}
          </ol>
          {activeRank && (
            <div className="compare">
              <h3>Matches with source {activeRank}</h3>
              {activePassages.map((p, i) => (
                <div className="pair" key={i}>
                  <div className="pair-meta">
                    {TYPE_LABEL[p.type]} · {p.words} words · {p.type === 'PARAPHRASE'
                      ? `${(p.matchRatio * 100).toFixed(0)}% meaning similarity`
                      : `${(p.matchRatio * 100).toFixed(0)}% identical`}
                  </div>
                  <div className="pair-cols">
                    <blockquote>
                      <em>Submitted</em>
                      {report.text.slice(p.start, p.end)}
                    </blockquote>
                    <blockquote style={{ borderColor: sourceColor(activeRank).solid }}>
                      <em>Source</em>
                      {p.sourceExcerpt}
                    </blockquote>
                  </div>
                </div>
              ))}
            </div>
          )}
          {!activeRank && report.sources.length > 0 && (
            <p className="muted">Click a source to compare the matching passages side by side.</p>
          )}
        </aside>
      </div>
    </main>
  );
}
