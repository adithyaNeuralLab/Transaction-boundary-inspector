package io.github.adithyaneurallab.tbi.actuator;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight zero-dependency HTML dashboard controller visualizing transaction timelines,
 * connection occupancy intervals, remote-call overlaps, repeated destinations, and risk badges.
 */
@RestController
public class TbiDashboardController {

    @GetMapping(value = "/tbi/dashboard", produces = MediaType.TEXT_HTML_VALUE)
    public String dashboard() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8"/>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                  <title>Transaction Boundary Inspector Dashboard</title>
                  <style>
                    body { font-family: system-ui, sans-serif; margin: 24px; background: #0f172a; color: #e2e8f0; }
                    h1 { margin-bottom: 4px; }
                    .sub { color: #94a3b8; margin-bottom: 20px; }
                    .cards { display: flex; gap: 16px; margin-bottom: 24px; }
                    .card { background: #1e293b; border-radius: 8px; padding: 16px 20px; min-width: 160px; }
                    .card .num { font-size: 28px; font-weight: 700; }
                    .tx { background: #1e293b; border-radius: 8px; padding: 16px; margin-bottom: 14px; border-left: 4px solid #38bdf8; }
                    .sev-WARN { border-left-color: #facc15; }
                    .sev-HIGH { border-left-color: #fb923c; }
                    .sev-CRITICAL { border-left-color: #ef4444; }
                    .badge { display: inline-block; padding: 2px 8px; border-radius: 12px; font-size: 12px; font-weight: 600; background: #334155; }
                    table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 13px; }
                    th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid #334155; }
                    .bar-wrap { background: #0f172a; height: 10px; border-radius: 4px; width: 180px; }
                    .bar { background: #38bdf8; height: 10px; border-radius: 4px; }
                    .bar-http { background: #f97316; }
                    .bar-sql { background: #22c55e; }
                    button { background: #38bdf8; color: #0f172a; border: none; padding: 8px 14px; border-radius: 6px; font-weight: 600; cursor: pointer; }
                  </style>
                </head>
                <body>
                  <h1>Transaction Boundary Inspector</h1>
                  <div class="sub">Live timeline view backed by <code>/actuator/tbi-timelines</code> &nbsp; <button onclick="load()">Refresh</button></div>
                  <div class="cards">
                    <div class="card"><div>Active TX</div><div class="num" id="activeCount">-</div></div>
                    <div class="card"><div>Suspected Leaks</div><div class="num" id="leakCount">-</div></div>
                    <div class="card"><div>Recent Completed</div><div class="num" id="recentCount">-</div></div>
                  </div>
                  <div id="list">Loading...</div>
                  <script>
                    async function load() {
                      const res = await fetch('/actuator/tbi-timelines');
                      const data = await res.json();
                      document.getElementById('activeCount').textContent = data.activeCount;
                      document.getElementById('leakCount').textContent = data.suspectedLeakCount;
                      document.getElementById('recentCount').textContent = data.recentCompletedCount;
                      const all = [...(data.suspectedLeaks || []), ...(data.active || []), ...(data.recentCompleted || [])];
                      const el = document.getElementById('list');
                      if (!all.length) { el.innerHTML = '<p>No transaction timelines captured yet.</p>'; return; }
                      el.innerHTML = all.map(tx => {
                        const durMs = (tx.totalDurationNanos / 1e6).toFixed(2);
                        const rows = (tx.events || []).map(ev => {
                          const offset = (ev.offsetFromStartNanos / 1e6).toFixed(2);
                          const d = ev.durationNanos ? (ev.durationNanos / 1e6).toFixed(2) + ' ms' : '-';
                          const pct = tx.totalDurationNanos > 0 ? Math.min(100, (ev.offsetFromStartNanos / tx.totalDurationNanos) * 100) : 0;
                          const cls = ev.type.startsWith('HTTP') ? 'bar-http' : (ev.type === 'SQL_EXECUTED' ? 'bar-sql' : '');
                          return `<tr><td>${ev.type}</td><td>${offset} ms</td><td>${d}</td><td>${ev.evidenceLevel || ''}</td><td>${ev.detail || ''}</td><td><div class="bar-wrap"><div class="bar ${cls}" style="width:${Math.max(4, pct)}%"></div></div></td></tr>`;
                        }).join('');
                        const findings = (tx.findings || []).map(f => `<div style="margin-top:6px;color:#fca5a5;"><strong>${f.code}</strong> (${f.severity}): ${f.summary}</div>`).join('');
                        return `<div class="tx sev-${tx.highestSeverity}">
                          <div><strong>${tx.transactionName || tx.correlationId}</strong> <span class="badge">${tx.highestSeverity}</span> <span class="badge">${tx.status}</span> &mdash; ${durMs} ms (HTTP: ${tx.httpCallCount}, SQL: ${tx.sqlExecutionCount}, Conn: ${tx.connectionAcquireCount}, Async: ${tx.asyncTaskCount})</div>
                          ${findings}
                          <table><thead><tr><th>Event</th><th>Offset</th><th>Duration</th><th>Evidence</th><th>Detail</th><th>Timeline</th></tr></thead><tbody>${rows}</tbody></table>
                        </div>`;
                      }).join('');
                    }
                    load();
                  </script>
                </body>
                </html>
                """;
    }
}
