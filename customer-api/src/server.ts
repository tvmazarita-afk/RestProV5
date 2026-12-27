import "dotenv/config";
import express from "express";
import cors from "cors";
import helmet from "helmet";
import morgan from "morgan";
import { router } from "./routes";

const app = express();
const origins = (process.env.CORS_ORIGINS || "").split(",").map(x => x.trim()).filter(Boolean);
app.use(helmet());
const allowedOrigins = new Set([...origins, "capacitor://localhost", "http://localhost", "https://localhost"]);
app.use(cors({
  origin: (origin, callback) => {
    // Native Capacitor requests may omit Origin; browser/PWA origins are allow-listed.
    if (!origin || allowedOrigins.has(origin) || allowedOrigins.has("*")) return callback(null, true);
    return callback(new Error("Origin is not allowed by RestPro Customer API"));
  }
}));
app.use(express.json({ limit: "1mb" }));
app.use(express.urlencoded({ extended: true, limit: "1mb" }));
app.use(morgan("combined"));
app.use("/api", router);
app.use((err: any, _req: express.Request, res: express.Response, _next: express.NextFunction) => {
  console.error(err);
  if (err?.code === "LIMIT_FILE_SIZE") return res.status(413).json({ error: "file_too_large" });
  res.status(500).json({ error: "internal_server_error" });
});
const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log("RestPro Customer API listening on " + port));