import { useEffect, useState } from "react";

function App() {
  const [url, setUrl] = useState("");
  const [links, setLinks] = useState([]);
  const [latest, setLatest] = useState(null);
  const [error, setError] = useState("");
  const [isLoading, setIsLoading] = useState(false);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    fetch("/api/links")
      .then(async (response) => {
        if (!response.ok) throw new Error("Could not load your saved links.");
        setLinks(await response.json());
      })
      .catch(() => setError("Could not reach the server. Make sure the Java app is running."));
  }, []);

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setLatest(null);
    setCopied(false);
    setIsLoading(true);

    try {
      const response = await fetch("/api/shorten", {
        method: "POST",
        headers: { "Content-Type": "text/plain" },
        body: url,
      });
      const result = await response.json();
      if (!response.ok) throw new Error(result.error || "Could not shorten this URL.");

      setLatest(result);
      setLinks((current) => [
        { code: result.code, originalUrl: result.originalUrl },
        ...current,
      ]);
      setUrl("");
    } catch (requestError) {
      setError(requestError.message || "Could not reach the server. Please try again.");
    } finally {
      setIsLoading(false);
    }
  }

  async function copyLink(shortUrl) {
    try {
      await navigator.clipboard.writeText(shortUrl);
      setCopied(true);
    } catch {
      setError("Clipboard access is unavailable. You can select and copy the link instead.");
    }
  }

  return (
    <main className="page-shell">
      <header className="topbar">
        <a className="brand" href="/" aria-label="Shortly home">
          <span className="brand-mark" aria-hidden="true">s</span>
          <span>shortly</span>
        </a>
        <span className="topbar-note"><span className="status-dot" /> Simple links. Lasting links.</span>
      </header>

      <section className="hero">
        <div className="eyebrow"><span className="sparkle">✳</span> YOUR LINKS, SIMPLIFIED</div>
        <h1>Make long links<br />feel <span>short and sweet.</span></h1>
        <p className="hero-copy">
          One less thing to copy, paste, and worry about. Create a tidy link that&apos;s ready to go wherever you do.
        </p>

        <div className="shortener-card">
          <form onSubmit={handleSubmit}>
            <label htmlFor="url-input">Paste your long URL here</label>
            <div className="input-row">
              <span className="link-icon" aria-hidden="true">↗</span>
              <input
                id="url-input"
                type="url"
                placeholder="https://example.com/a/very/long/link"
                value={url}
                onChange={(event) => setUrl(event.target.value)}
                maxLength={2048}
                required
              />
              <button type="submit" disabled={isLoading}>
                {isLoading ? "Shortening…" : "Shorten link"}
                {!isLoading && <span aria-hidden="true"> →</span>}
              </button>
            </div>
          </form>

          {error && <p className="message error-message" role="alert">{error}</p>}

          {latest && (
            <div className="result-card" aria-live="polite">
              <div className="result-icon" aria-hidden="true">✓</div>
              <div className="result-content">
                <span className="result-label">YOUR SHORT LINK IS READY</span>
                <a className="result-url" href={latest.shortUrl} target="_blank" rel="noreferrer">
                  {latest.shortUrl}
                </a>
              </div>
              <button className="copy-button" onClick={() => copyLink(latest.shortUrl)} type="button">
                {copied ? "Copied!" : "Copy link"}
              </button>
            </div>
          )}

          <div className="card-footer">
            <span><span className="tiny-check">✓</span> Free, no account needed</span>
            <span><span className="tiny-check">✓</span> Links stay saved</span>
          </div>
        </div>

        <div className="trust-note"><span className="lock-icon" aria-hidden="true">⌑</span> Your links are saved on this server and ready when you return.</div>
      </section>

      <section className="links-section" aria-labelledby="links-heading">
        <div className="section-heading">
          <div>
            <span className="section-kicker">YOUR LITTLE LINK LIBRARY</span>
            <h2 id="links-heading">Recently shortened</h2>
          </div>
          <span className="link-count">{links.length} {links.length === 1 ? "link" : "links"}</span>
        </div>
        {links.length === 0 ? (
          <div className="empty-state">Your new short links will show up here.</div>
        ) : (
          <div className="links-list">
            {links.map((link) => (
              <article className="link-row" key={link.code}>
                <div className="link-row-icon" aria-hidden="true">↗</div>
                <div className="link-details">
                  <a href={link.shortUrl} target="_blank" rel="noreferrer">
                    {link.shortUrl}
                  </a>
                  <span title={link.originalUrl}>{link.originalUrl}</span>
                </div>
                <button
                  type="button"
                  className="row-copy"
                  aria-label={`Copy ${link.shortUrl}`}
                  onClick={() => copyLink(link.shortUrl)}
                >
                  Copy
                </button>
              </article>
            ))}
          </div>
        )}
      </section>

      <footer className="footer">Small links, big possibilities. <span>✳</span></footer>
    </main>
  );
}

export default App;
