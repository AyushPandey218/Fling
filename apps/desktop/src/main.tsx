import { StrictMode, useCallback, useState } from "react";
import { createRoot } from "react-dom/client";
import { Nearby } from "./Nearby";
import "./style.css";

function Workspace() {
  const [files, setFiles] = useState<File[]>([]);
  const [nearby, setNearby] = useState(false);
  const close = useCallback(() => setNearby(false), []);
  return (
    <main>
      <header>
        <svg viewBox="0 0 48 48" width="34" aria-hidden="true">
          <path fill="currentColor" d="M28 3 20 18C12 12 9 26 18 25L13 35Q11 38 9 34L4 20Q2 14 8 12Z M20 45 28 30C36 36 39 22 30 23L35 13Q37 10 39 14L44 28Q46 34 40 36Z" />
        </svg>
        <h1>Fling</h1>
        <button className="nearby" onClick={() => setNearby(true)}>Nearby devices</button>
      </header>
      <section aria-label="File selection">
        <label>
          <input type="file" multiple onChange={({ currentTarget }) => {
            if (currentTarget.files?.length) setFiles(Array.from(currentTarget.files));
            currentTarget.value = "";
          }} />
          <strong aria-hidden="true">{files.length || "+"}</strong>
          {files.length ? "Change files" : "Choose files"}
        </label>
        <output>{files.length === 1 ? files[0].name : files.length ? files.length + " files" : ""}</output>
        {files.length > 0 && <button onClick={() => setFiles([])}>Clear selection</button>}
      </section>
      {nearby && <Nearby close={close} />}
      <footer>Pairing and sending are coming in a later build.</footer>
    </main>
  );
}

createRoot(document.getElementById("root")!).render(<StrictMode><Workspace /></StrictMode>);
