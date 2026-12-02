import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import "./styles/theme.css";
import "./styles/app.css";
import { App } from "./App";

const container = document.getElementById("root");
if (!container) throw new Error("index.html 缺少 #root");

createRoot(container).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
