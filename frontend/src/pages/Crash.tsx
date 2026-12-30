/** The last net: a page that failed to draw says so plainly, without details. */
export const Crash = () => (
  <main className="none big" role="alert">
    <h1>Something went wrong on this page</h1>
    <p>Your basket and account are safe. Loading the page again usually helps.</p>
    <p>
      <button type="button" className="btn" onClick={() => window.location.reload()}>
        Load it again
      </button>
    </p>
    <p>
      <a href="/" className="ul">
        Go to the front page
      </a>
    </p>
  </main>
);
