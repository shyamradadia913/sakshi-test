import { useState, type ReactNode } from 'react';

type Incident = {
  id: string;
  title: string;
  severity: 'Critical' | 'High' | 'Medium';
  status: 'Investigating' | 'Contained';
  host: string;
  source: string;
  updated: string;
  alertCount: number;
};

const incidents: Incident[] = [
  { id: 'INC-2026-0042', title: 'Web server compromise', severity: 'Critical', status: 'Investigating', host: 'WEB-01', source: '203.0.113.45', updated: '2 min ago', alertCount: 18 },
  { id: 'INC-2026-0041', title: 'Credential stuffing attempt', severity: 'High', status: 'Contained', host: 'LOGIN-01', source: '198.51.100.24', updated: '38 min ago', alertCount: 27 },
  { id: 'INC-2026-0039', title: 'Suspicious outbound beacon', severity: 'High', status: 'Investigating', host: 'WS-014', source: '10.20.1.25', updated: '1 hr ago', alertCount: 9 },
  { id: 'INC-2026-0037', title: 'Unapproved script execution', severity: 'Medium', status: 'Contained', host: 'WS-022', source: '10.20.1.91', updated: '3 hr ago', alertCount: 4 },
];

const timeline = [
  { time: '10:00:00', title: 'Brute-force authentication attempts', detail: '7 failed logins across unique accounts', type: 'auth', tags: ['T1110.003'] },
  { time: '10:00:35', title: 'Authentication succeeded', detail: 'Admin account login from 203.0.113.45', type: 'auth', tags: ['T1078'] },
  { time: '10:01:00', title: 'Web shell uploaded', detail: 'POST /uploads/shell.php returned HTTP 200', type: 'web', tags: ['T1505.003', 'T1105'] },
  { time: '10:01:30', title: 'Suspicious shell spawned', detail: 'bash launched as a child of nginx', type: 'endpoint', tags: ['T1059.004'] },
  { time: '10:02:00', title: 'Outbound connection established', detail: 'WEB-01 contacted 198.51.100.77:443', type: 'network', tags: ['T1071.001'] },
];

function Icon({ name }: { name: 'grid' | 'shield' | 'clock' | 'bell' | 'search' | 'chevron' | 'send' | 'check' }) {
  const paths: Record<'grid' | 'shield' | 'clock' | 'bell' | 'search' | 'chevron' | 'send' | 'check', ReactNode> = {
    grid: <><rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/></>,
    shield: <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z"/>,
    clock: <><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></>,
    bell: <><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9"/><path d="M10 21h4"/></>,
    search: <><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></>,
    chevron: <path d="m9 18 6-6-6-6"/>,
    send: <><path d="M22 2 11 13"/><path d="m22 2-7 20-4-9-9-4Z"/></>,
    check: <path d="m5 12 4 4L19 6"/>
  };
  return <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">{paths[name]}</svg>;
}

export default function App() {
  const [selected, setSelected] = useState(incidents[0]);
  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState('');
  const [approved, setApproved] = useState(false);

  const ask = () => {
    if (!question.trim()) return;
    setAnswer('The evidence indicates an external authentication compromise followed by web shell execution. Prioritize isolating WEB-01 and blocking 203.0.113.45.');
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand"><span className="brand-mark">S</span><span>SAKSHI</span></div>
        <nav aria-label="Primary navigation">
          <button><Icon name="grid"/>Overview</button>
          <button className="active"><Icon name="shield"/>Incidents<span className="nav-count">4</span></button>
          <button><Icon name="clock"/>Activity</button>
        </nav>
        <div className="analyst"><div className="avatar">AK</div><div><strong>Alex Kim</strong><small>Security Analyst</small></div></div>
      </aside>

      <main>
        <header className="topbar">
          <div><span className="eyebrow">Incident command</span><h1>Security incidents</h1></div>
          <div className="top-actions"><span className="sample-label">Sample data</span><button className="icon-button" aria-label="Search"><Icon name="search"/></button><button className="icon-button notification" aria-label="Notifications"><Icon name="bell"/></button></div>
        </header>

        <div className="workspace">
          <section className="incident-list" aria-label="Incident list">
            <div className="list-heading"><strong>All incidents</strong><span>{incidents.length}</span></div>
            {incidents.map((incident) => (
              <button key={incident.id} className={`incident-row ${selected.id === incident.id ? 'selected' : ''}`} onClick={() => setSelected(incident)}>
                <span className={`severity ${incident.severity.toLowerCase()}`} />
                <span className="incident-copy">
                  <strong>{incident.title}</strong>
                  <small>{incident.id} · {incident.host}</small>
                </span>
                <span className="row-meta"><small>{incident.updated}</small><b>{incident.alertCount}</b></span>
              </button>
            ))}
          </section>

          <section className="incident-detail">
            <div className="detail-header">
              <div>
                <div className="breadcrumbs">Incidents <Icon name="chevron"/> {selected.id}</div>
                <h2>{selected.title}</h2>
                <div className="badges"><span className="badge critical">{selected.severity}</span><span className="badge">{selected.status}</span></div>
              </div>
              <button className="contain-button">Contain incident</button>
            </div>

            <div className="detail-grid">
              <div className="left-column">
                <section className="panel timeline-panel">
                  <div className="panel-heading"><div><span>Attack timeline</span><small>5 correlated events</small></div><button>Filter</button></div>
                  <div className="timeline">
                    {timeline.map((event, index) => (
                      <div className="timeline-item" key={event.time}>
                        <div className="timeline-marker"><span className={`dot ${event.type}`}>{index + 1}</span></div>
                        <div className="timeline-content">
                          <time>{event.time}</time>
                          <strong>{event.title}</strong>
                          <p>{event.detail}</p>
                          <div className="attack-tags">{event.tags.map((tag) => <span key={tag}>{tag}</span>)}</div>
                        </div>
                      </div>
                    ))}
                  </div>
                </section>

                <section className="panel question-panel">
                  <div className="panel-heading"><span>Ask SAKSHI</span></div>
                  <div className="question-box">
                    <textarea value={question} onChange={(event) => setQuestion(event.target.value)} placeholder="Ask about this incident..." />
                    <button onClick={ask} aria-label="Send question"><Icon name="send"/></button>
                  </div>
                  {answer && <div className="answer"><span>AI summary</span><p>{answer}</p></div>}
                </section>
              </div>

              <aside className="right-column">
                <section className="panel containment">
                  <div className="panel-heading"><div><span>Containment preview</span><small>Requires approval</small></div></div>
                  <div className="action-summary">
                    <div className="action-icon"><Icon name="shield"/></div>
                    <div><strong>Isolate WEB-01</strong><p>Quarantine endpoint from the network</p></div>
                  </div>
                  <div className="impact">
                    <div><span>Impact</span><strong>1 host</strong></div>
                    <div><span>Network</span><strong>Fully isolated</strong></div>
                  </div>
                  <label className="approval"><input type="checkbox" checked={approved} onChange={(event) => setApproved(event.target.checked)} /><span><b>Approve containment</b><small>I reviewed the affected host and impact.</small></span></label>
                  <button className="approve-button" disabled={!approved} onClick={() => setApproved(true)}>{approved ? <><Icon name="check"/> Approved</> : 'Approve action'}</button>
                </section>

                <section className="panel summary">
                  <div className="panel-heading"><span>Incident summary</span></div>
                  <dl><div><dt>Source IP</dt><dd>{selected.source}</dd></div><div><dt>Affected host</dt><dd>{selected.host}</dd></div><div><dt>Alerts</dt><dd>{selected.alertCount}</dd></div></dl>
                </section>
              </aside>
            </div>
          </section>
        </div>
      </main>
    </div>
  );
}
