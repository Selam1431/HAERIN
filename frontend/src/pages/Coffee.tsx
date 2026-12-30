import { Go, Pic, useTitle } from '../components/ui';
import { COFFEE } from '../content/journal';
import { scene } from '../content/photos';

export default function Coffee() {
  useTitle('Coffee, poured slowly');
  return (
    <main className="coffee">
      <header className="ph2">
        <Go to="/atlas/et" className="ul">
          Ethiopia
        </Go>
        <h1>Coffee, poured slowly</h1>
      </header>
      {COFFEE.map((c, i) => (
        <section className={i % 2 ? 'spread flip' : 'spread'} key={c.image}>
          <Pic src={scene(c.image)} alt={c.alt} position={c.position} />
          <div>
            <h2>{c.title}</h2>
            <p>{c.text}</p>
          </div>
        </section>
      ))}
    </main>
  );
}
