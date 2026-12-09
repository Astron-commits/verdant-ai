export function About() {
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
          <div><strong>Análisis transparente</strong><span>Sin inteligencia artificial externa: cada resultado se explica con la ficha botánica y la fuente de la que procede.</span></div>
          <div><strong>Educación ambiental</strong><span>Lenguaje claro para que cualquiera cuide mejor sus plantas.</span></div>
        </div>
        <p className="motto">«El conocimiento es libre. La naturaleza nos une.»</p>
      </div>
    </section>
  );
}
