import { useState } from 'react';
import * as API from '../services/backendApi';
import styles from './CommandCentre.module.css';

const min = v => `${v.toFixed(1)} min`;

/** Measures the capacity-aware plan against an exact min-cost flow plan and a lower bound no plan can beat. */
export default function OptimalityPanel({ scenarioId, params }) {
  const [gap, setGap] = useState(null);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState('');

  async function run() {
    setRunning(true);
    setError('');
    try {
      setGap(await API.measureOptimality(scenarioId, params || {}));
    } catch (e) {
      setError(e.message);
    } finally {
      setRunning(false);
    }
  }

  const saved = gap ? gap.greedyMinutes - gap.flowMinutes : 0;
  return (
    <section className={styles.section}>
      <h2>How close to optimal?</h2>
      <p className={styles.hint}>
        Capacity-aware places one group at a time. Min-cost flow places everyone at once. Both are compared with the
        lowest average trip any plan could reach on empty roads.
      </p>
      <button className={styles.btnGhost} onClick={run} disabled={running || !scenarioId}>
        {running ? 'Solving…' : '🎯 Compare with the optimal plan'}
      </button>
      {error && <p className={styles.error} role="alert">{error}</p>}
      {gap && (
        <>
          <div className={styles.verdict}>
            <p>
              Min-cost flow houses <b>{gap.maxHoused.toLocaleString()}</b> people with an average trip of{' '}
              <b>{min(gap.flowMinutes)}</b>
              {saved >= 0.05 && <>, <b>{min(saved)} shorter</b> than capacity-aware</>}.
            </p>
          </div>
          <table className={styles.table}>
            <thead>
              <tr><th>Metric</th><th>Capacity-aware</th><th>Min-cost flow</th></tr>
            </thead>
            <tbody>
              <tr><td>Evacuees housed</td><td>{gap.greedyHoused.toLocaleString()}</td><td>{gap.maxHoused.toLocaleString()}</td></tr>
              <tr><td>From hazard zones ({gap.inHazardZone.toLocaleString()})</td><td>{gap.greedyHazardHoused.toLocaleString()}</td><td>{gap.flowHazardHoused.toLocaleString()}</td></tr>
              <tr><td>Avg travel time</td><td>{min(gap.greedyMinutes)}</td><td>{min(gap.flowMinutes)}</td></tr>
              <tr><td>Above lower bound ({min(gap.lowerBoundMinutes)})</td><td>{gap.gapPercent.toFixed(1)}%</td><td>{gap.flowGapPercent.toFixed(1)}%</td></tr>
              <tr><td>Worst travel time</td><td>{min(gap.greedyWorstMinutes)}</td><td>{min(gap.flowWorstMinutes)}</td></tr>
              <tr><td>Compute time</td><td>{gap.greedyMs.toLocaleString()} ms</td><td>{gap.flowMs.toLocaleString()} ms</td></tr>
            </tbody>
          </table>
        </>
      )}
    </section>
  );
}
