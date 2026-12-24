import React from "react";
import { createRoot } from "react-dom/client";
import App from "./App.jsx";
import { setUpBackButton } from "./mobile.js";
import "./styles.css";
import "./touch.css";

setUpBackButton();

createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
);
