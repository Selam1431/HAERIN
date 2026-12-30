import { useTitle } from '../components/ui';
import credits from '../content/credits.json';

// Creative Commons asks for a link to the licence beside each credit.
const LICENCE = /CC (BY(?:-SA)?) (\d\.\d)|CC0|Pexels License|Unsplash License/;
const linkFor = ([name, kind, version]: RegExpExecArray) =>
  kind
    ? `https://creativecommons.org/licenses/${kind.toLowerCase()}/${version}/`
    : name === 'CC0'
      ? 'https://creativecommons.org/publicdomain/zero/1.0/'
      : name === 'Pexels License'
        ? 'https://www.pexels.com/license/'
        : 'https://unsplash.com/license';

function Source({ text }: { text: string }) {
  const found = LICENCE.exec(text);
  if (!found) return text;
  const end = found.index + found[0].length;
  return (
    <>
      {text.slice(0, found.index)}
      <a href={linkFor(found)} target="_blank" rel="noreferrer">
        {found[0]}
      </a>
      {text.slice(end)}
    </>
  );
}

export default function Credits() {
  useTitle('Photograph credits');
  return (
    <main className="abt">
      <h1>Photograph credits</h1>
      <p className="pt">
        The store on the front page is a generated picture. Food, places and people are photographs
        and film from the libraries below.
      </p>
      <ul>
        {credits.map((c) => (
          <li key={c.subject + c.source}>
            <b>{c.subject}</b>
            <span>{c.author}</span>
            <span>
              <Source text={c.source} />
            </span>
          </li>
        ))}
      </ul>
    </main>
  );
}
