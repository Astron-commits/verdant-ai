import { useEffect, useRef, useState } from 'react';
import { ApiError, api } from './api/client';
import type { AnalysisResult, ApiErrorBody, Observation, PlatformStatus } from './types';
import { Header, type View } from './components/Header';
import { Hero } from './components/Hero';
import { UploadSection } from './components/UploadSection';
import { Results } from './components/Results';
import { ReportOptions } from './components/ReportOptions';
import { About } from './components/About';
import { KnowledgeBase } from './components/KnowledgeBase';
import { Footer } from './components/Footer';
import { StatusBanner } from './components/StatusBanner';

export default function App() {
  const [view, setView] = useState<View>(() => (window.location.hash === '#base' ? 'base' : 'home'));
  const [status, setStatus] = useState<PlatformStatus | null>(null);
  const [offline, setOffline] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ApiErrorBody | null>(null);
  const [result, setResult] = useState<AnalysisResult | null>(null);
  const [resetKey, setResetKey] = useState(0);
  const resultsRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    api.status().then((s) => { setStatus(s); setOffline(false); }).catch(() => setOffline(true));
  }, []);

  const scrollTo = (anchor: string) => {
    requestAnimationFrame(() => document.getElementById(anchor)?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  };

  const navigate = (v: View, anchor?: string) => {
    setView(v);
    window.history.replaceState(null, '', v === 'base' ? '#base' : `#${anchor ?? 'inicio'}`);
    if (v === 'base') window.scrollTo({ top: 0, behavior: 'smooth' });
    else setTimeout(() => scrollTo(anchor ?? 'inicio'), 30);
  };

  const submit = async (files: { file: File; slot: number }[], observation: Observation) => {
    setBusy(true);
    setError(null);
    setResult(null);
    try {
      const r = await api.analyze(files, observation);
      setResult(r);
      setTimeout(() => resultsRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 50);
    } catch (e) {
      setError(e instanceof ApiError ? e.body : { code: 'UNKNOWN', message: 'Error inesperado.', retryable: true });
    } finally {
      setBusy(false);
    }
  };

  const newAnalysis = () => {
    setResult(null);
    setError(null);
    setResetKey((k) => k + 1);
    scrollTo('observa');
  };

  return (
    <>
      <Header view={view} onNavigate={navigate} />
      <StatusBanner status={status} offline={offline} />
      <main>
        {view === 'home' ? (
          <>
            <Hero onAnalyze={() => scrollTo('observa')} />
            <UploadSection status={status} busy={busy} error={error} resetKey={resetKey} onSubmit={submit} />
            {result && (
              <section className="section results" ref={resultsRef} id="resultados">
                <div className="container">
                  <div className="section-head"><h2>Resultados del análisis</h2></div>
                  <Results result={result} onAddPhotos={() => scrollTo('observa')} />
                  {result.status === 'COMPLETED' && (
                    <ReportOptions key={result.analysisId} analysisId={result.analysisId} onNewAnalysis={newAnalysis} />
                  )}
                </div>
              </section>
            )}
            <About />
          </>
        ) : (
          <KnowledgeBase />
        )}
      </main>
      <Footer />
    </>
  );
}
