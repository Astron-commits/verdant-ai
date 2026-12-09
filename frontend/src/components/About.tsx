import { PhotoBand } from './PhotoBand';
import { HOJAS_ROJIZAS } from './photos';

export function About({ onOpenBase }: { onOpenBase: () => void }) {
  return (
    <section id="acerca" className="section about">
      <div className="container about-inner">
        <h2>El conocimiento crece cuando se comparte.</h2>
        <p>
          VERDANT AI nace con la idea de acercar la botánica a todas las personas. Creemos que comprender la naturaleza
          es el primer paso para protegerla. Por eso, reunimos tecnología, investigación y conocimiento abierto para
          ayudar a identificar plantas, comprender sus necesidades y promover una relación más responsable con el medio
          ambiente.
        </p>
        <div className="pillars">
          <div><strong>Base botánica abierta</strong><span>Especies, enfermedades y plagas con fuentes registradas y actualizables.</span></div>
          <div><strong>Análisis transparente</strong><span>Modelos abiertos de reconocimiento visual que funcionan en tu navegador (sin Gemini ni DeepSeek): cada resultado indica qué modelo lo propuso, la ficha botánica y la fuente de la que procede.</span></div>
          <div><strong>Educación ambiental</strong><span>Lenguaje claro para que cualquiera cuide mejor sus plantas.</span></div>
        </div>
        <PhotoBand photo={HOJAS_ROJIZAS} eyebrow="Y después del informe" title="Observar es el primer paso para cuidar" reverse dark>
          <p>Descarga tu informe en PDF, aplica las recomendaciones y vuelve a observar tu planta en unos días: comparar
            fotos te ayudará a saber si mejora.</p>
          <p>¿Quieres aprender más? En la <a href="#base" onClick={(e) => { e.preventDefault(); onOpenBase(); }}>Base botánica</a> encontrarás especies, enfermedades, plagas y
            las fuentes de cada ficha.</p>
        </PhotoBand>
        <p className="motto">«El conocimiento es libre. La naturaleza nos une.»</p>
      </div>
    </section>
  );
}
