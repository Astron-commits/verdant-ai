import { useEffect, useRef, useState } from 'react';
import { api, errorBody } from './api/client';
import type { AnalysisResult, ApiErrorBody, PlatformStatus } from './types';
import { PhotoBand } from './components/PhotoBand';
import { MARGARITAS } from './components/photos';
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
  const [progress, setProgress] = useState<{ step: string; fraction: number | null } | null>(null);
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

  const submit = async (files: { file: File; slot: number }[]) => {
    setBusy(true);
    setError(null);
    setResult(null);
    setProgress(null);
    try {
      const r = await api.analyze(files, (step, fraction) => setProgress({ step, fraction }));
      setResult(r);
      setTimeout(() => resultsRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' }), 50);
    } catch (e) {
      setError(errorBody(e) ?? { code: 'UNKNOWN', message: 'Error inesperado.', retryable: true });
    } finally {
      setBusy(false);
      setProgress(null);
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
            <UploadSection status={status} busy={busy} error={error} resetKey={resetKey} progress={progress} onSubmit={submit} />
            <section className="section band-section" aria-label="Qué verás después de PLANTEAR">
              <div className="container">
                <PhotoBand photo={MARGARITAS} eyebrow="Después de PLANTEAR" title="Resultados honestos, paso a paso">
                  <p>VERDANT compara lo que observaste con su base botánica y te dice con claridad qué tan segura es cada conclusión:</p>
                  <ul className="band-list">
                    <li><strong>Identificación</strong> confirmada, probable o incierta, con los rasgos que coinciden.</li>
                    <li><strong>Salud de la planta</strong> y los síntomas que indicaste o que se notan en la foto.</li>
                    <li><strong>Problemas sospechados</strong> y recomendaciones con su fuente.</li>
                  </ul>
                  <p className="band-note">Cuantos más rasgos marques (hoja, flor, fruto), más preciso será el resultado.</p>
                </PhotoBand>
              </div>
            </section>
            {result && (
              <section className="section results" ref={resultsRef} id="resultados">
                <div className="container">
                  <div className="section-head"><h2>ANÁLISIS DE SALUD VEGETAL</h2><p>Resultado automático a partir de tus fotografías y de la base botánica de VERDANT.</p></div>
                  <Results result={result} onAddPhotos={() => scrollTo('observa')} />
                  {result.status === 'COMPLETED' && (
                    <ReportOptions key={result.analysisId} analysisId={result.analysisId} onNewAnalysis={newAnalysis} />
                  )}
                </div>
              </section>
            )}
            <About onOpenBase={() => navigate('base')} />
          </>
        ) : (
          <KnowledgeBase />
        )}
      </main>
      <Footer />
    </>
  );
}
