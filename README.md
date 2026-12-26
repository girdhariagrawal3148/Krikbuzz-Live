# Krikbuzz Live

**Want a public link?** Follow [the GitHub, Atlas, Groq and Render deployment guide](DEPLOYMENT.md). The supplied Dockerfile builds the frontend and backend together.

A single Spring Boot process serves a React match centre, REST endpoints and native WebSockets. MongoDB is the durable store. The bundled demo simulates India vs Australia, with a 2.5-second delivery interval, two T20 innings and a new round after each result. Players and events are simulated. Four messages marked Demo and an opening spell populate a fresh database.

## Run locally

Install the JDK specified by `<java.version>` in `pom.xml`, Maven 3.9, Node 22.12 or later, npm and MongoDB. Set `JAVA_HOME` to that JDK. Start MongoDB on the loopback interface. From the project directory run these in order.

```sh
npm ci
node scripts/download-model.mjs
npm run build
mvn package
```

The model download is about 491 MB. The script checks the file hash before saving it in the ignored .local directory. Vite builds React into `dist/static`. Maven copies that folder onto the Java classpath and into the executable JAR. The React build survives `mvn clean`. Repeat `npm run build` after frontend changes and before packaging.

If the homepage returns 404 while `/api/health` works, stop the running Java app, run `npm run build` followed by `mvn package`, then start it again. Spring looks for the homepage at startup. In VS Code, reload the Maven project after changing `pom.xml` so the Java Run button uses the same resources.

When upgrading from the original flat Java layout, stop the old JAR and run `mvn clean`, `npm run build` and `mvn package` in that order. This removes obsolete controller classes before packaging the frontend and backend together.

On Windows, run `./start.ps1` in PowerShell. It can also use the JDK shipped with the VS Code Java extension if JAVA_HOME is missing or stale. Alternatively use two terminals on any platform.

```sh
npm run ai
```

```sh
java -jar target/krikbuzz-1.0.0.jar
```

Open [the match centre](http://localhost:8080). Use Sign in → Create an account to predict or chat. Asking questions and watching are public. The bell requests browser permission for wicket notifications while a tab is connected. Voice input uses the browser’s speech recognition service where available. The service worker caches the production shell. After a successful online visit the most recent scorecard is readable offline with a stale-score indicator. Service workers, the microphone and notifications require a secure origin or localhost. For frontend development use `npm run dev` with the API on port 8080.

## Backend layout

The Spring Boot entry point is `src/main/java/live/krikbuzz/Krikbuzz.java`. The packages below are relative to that directory.

| Package | Responsibility |
| --- | --- |
| `controller` | HTTP paths, request binding and responses for health, auth, matches, chat and predictions |
| `service` | Authentication, simulation, prediction rules, chat limits, moderation and AI calls |
| `repository` | Spring Data MongoDB queries, inserts and updates for each collection |
| `model` | Stored documents and embedded scorecard records. Type aliases retain the original MongoDB document identifiers in `_class`. |
| `dto` | Request and response records, including the public account view |
| `domain` | Cricket scoring and factual commentary options |
| `exception` | Shared service errors and HTTP error responses |
| `config`, `websocket` | WebSocket route registration, replay and delivery |

For example, `PredictionController` binds a pick and authenticates the fan through `AuthService`. `PredictionService` validates the next over and calls `PredictionRepository` to store the pick. The simulator, prediction service and socket registration share the `MatchFeed` monitor so a delivery cannot race a pick or a reconnect.

## Configuration

| Variable | Default or behavior |
| --- | --- |
| PORT | 8080 |
| MONGODB_URI | mongodb://127.0.0.1:27017/krikbuzz with a four-second selection timeout |
| SPRING_DATA_MONGODB_DATABASE | Optional database name. Takes priority over the database in the connection string. The default is `krikbuzz` if both omit the name. |
| ADMIN_EMAIL, ADMIN_PASSWORD | Optional pair for provisioning the initial admin. Set before the first start with that email. An existing fan cannot be promoted this way. Changing the environment does not rotate a stored password. |
| LLM_URL | http://127.0.0.1:8091/v1/chat/completions. Override with the full OpenAI-compatible chat endpoint to use a hosted model. |
| LLM_MODEL, LLM_API_KEY | Hosted model identifier and optional server-only bearer key |
| LLM_REUSE_STYLES | Defaults to false for per-delivery model calls. The Render demo sets true to reuse a style per delivery situation and outcome, and one recap ordering. Names, scores and answers are always computed afresh. |
| MODEL_PATH | Local inference file, default .local/qwen.gguf |

Use a dedicated database. Serve the public API over HTTPS with WebSocket upgrades enabled and keep MongoDB and the local model private. A hosted model can receive chat text, unrecognized questions for classification, and match facts. No email or authentication token is necessary for inference. Signup always creates a fan. Passwords are bcrypt hashes. Random opaque tokens expire after seven days and only token digests are stored in MongoDB. Sign-out revokes the session. The browser stores the token locally, so any production deployment should enforce a restrictive content security policy and protect against script injection.

## API

All bodies and responses use JSON. Send `Authorization: Bearer <token>` for protected routes. The only match is `demo`. Match-relative paths below start at `/api/matches/demo`.

| Method and path | Behavior |
| --- | --- |
| GET /api/health | {"status":"ok"} |
| POST /api/auth/signup | email, password (8 characters minimum, 72 bytes maximum), name |
| POST /api/auth/login | email and password. Both auth routes return token and user |
| POST /api/auth/logout | Revoke the bearer token |
| GET /api/matches | Array with score, recent balls, seq and next prediction window |
| GET /balls?since=12 | All balls with seq greater than 12, in order, in a balls array |
| POST /predictions | Signed-in fan submits innings, over, bucket and optionally round. Copy innings and over from next. |
| GET /predictions | Current fan’s picks and awarded points |
| GET /leaderboard | Top 100 users for this round, sorted by points then exact picks |
| GET or POST /chat | Last 60 messages or signed-in submission with text. Five accepted messages per rolling ten seconds. Abuse returns 422 and throttling returns 429. |
| POST /ask | Send `question` (up to 500 characters) and optionally `previous` (the preceding answer for player references). Returns `answer`. |
| GET /recaps | Last two completed innings with three highlights each |
| POST /simulate | An admin advances the simulator one delivery |
| WS /ws?matchId=demo&since=12 | JSON events with type ball, commentary, leaderboard, recap or chat |

The first over has over=1 and labels 0.1 through 0.6. Wides and no-balls add one extra and leave the legal count unchanged. A no-ball carries a free hit through further illegal balls. The simulation excludes byes, run-outs and runs off the bat on no-balls. Each ball carries a score snapshot, with the first innings retained during the chase. A chase ends on passing the first total, losing ten wickets or using 120 legal balls. A tie starts a fresh round. Sequence numbers continue across rounds.

## Walkthrough

**How replay stays ordered.** A single sequencer persists the delivery before broadcasting. Registration and publication share the match lock. Registration captures a high watermark and installs the peer atomically. A single writer per socket sends every sequence from the supplied cursor through the watermark, then drains buffered live events. The 512 most recent frames are shared in memory. Older history is fetched in pages of 64. Slow consumers that overflow the bounded event queue are disconnected for replay. The React client rejects gaps, deduplicates and reconnects with its last contiguous sequence. Only ball events advance that cursor. Commentary patches carry the original sequence. The UI retains up to 60 recent balls, while full history remains available over REST.

**How predictions lock.** The same match lock orders validation and insert against the first delivery of an over, including a wide. A compound unique index on round, innings, over and user prevents duplicate picks. Ranges are 0-5, 6-10 and 11+. The over-ending delivery settles pending picks using the actual runs including extras. Exact, adjacent and distant buckets get 10, 3 and 0. Final partial overs settle too. The new round has a separate standings table. A prediction for an over never played earns nothing.

**Ask in your own words.** Try “whts the scroe”, “Virat Kholi kitne run?”, “his strike rate?”, “Who dismissed Gill?”, “runs after 2 overs?”, “last six balls”, “what happened at 0.3?” or “top 3 batters”. The dialog keeps eight exchanges while open. It sends the preceding answer as a name hint for follow-ups. If several names match, the app asks which player you mean. Use up to five short questions in one message. A range such as “last 2 overs” counts completed overs. “This over” includes the over in progress. Illegal deliveries can share a label, so a ball lookup can show several deliveries.

**How answers stay grounded.** The server normalizes common typos and phrasing, recognizes player names, teams, time ranges and statistics, and can ask the model to classify unfamiliar phrasing. It accepts only a known label from the classifier. It computes each response from a single saved scorecard and, when needed, a projection of deliveries from the same round through that sequence. Prior replies cannot supply scores or other numbers. Try “Who is the top scorer?”, “How many sixes?”, “What happened last ball?” or “What is the target?” in a chase. Unknown or out-of-scope questions get a refusal. Qwen or the configured hosted model selects among server-rendered factual answers. Try “How many runs has Rohit Sharma scored?” or “Who has the most wickets?” for individual figures. Boundary counts default to the current innings. Add “in this match” to include both innings. No free-form model text reaches a fan. Commentary uses the same constrained approach with the delivery and its attached player and team figures. The ball carries a deterministic line immediately. A separate bounded worker selects the final wording, stores changes and publishes a patch. The model also chooses which verified innings highlight leads the recap. Moderation combines normalized abuse patterns with an LLM classifier. If the model is unavailable, slow or malformed, commentary and Q&A use the verified default and moderation has only the local word filter. Moderation can make mistakes. The historical opening spell uses deterministic lines.

**What breaks first at 100,000 fans.** Each snapshot includes the batting and bowling tables. Even a 3 KB payload times 100,000 sockets every 2.5 seconds would require about 120 MB/s before overhead. Socket memory, outbound bandwidth, slow writes and replay bursts are the first risks. Standings currently scan picks for a round and local CPU inference serializes requests. This build runs a single match writer and hub. Do not point two running writers at the same database. For scale, separate a fenced single writer from stateless WebSocket gateways, distribute committed events via Redis pub/sub, recover gaps from MongoDB, send compact deltas between snapshots and precompute standings. Move rate limits into shared atomic storage and isolate inference capacity. Redis distribution and background Web Push are not implemented.

## Verification

`mvn test` covers scoring, AI responses, moderation, fallback behavior and simulator handover. After packaging, `npm test` starts a separate local server on 8095 with generated admin credentials and the persistent krikbuzz_checks database. It creates test accounts and messages, advances only that fixture and stops the child process. Run the AI sidecar to exercise model calls. With BASE_URL set, `npm run test:remote` targets an existing test instance and writes sample fan data. The latency check compares server timestamps to the client clock, so use synchronized clocks. To run the read-only homepage and fan-out checks set BASE_URL and use `node --test --test-name-pattern="homepage|fan-out" tests/contract.test.mjs`.

## Assets

The Qwen2.5 0.5B Instruct GGUF weights come from [Qwen’s model repository](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF). The stadium photograph was generated with the built-in image generation tool and saved as public/stadium.png. The prompt was

> Photorealistic panoramic website banner photograph, landscape 2.6:1 aspect ratio. A packed Indian cricket stadium at blue hour as viewed from the upper stand looking slightly down across the emerald oval field. A distinctive luminous bank of stadium floodlights on a tall lattice tower on the right third shines bright white with atmospheric rays against deep midnight navy blue clouds, with smaller lights following the curved grandstand. A subtle violet pink sunset streak near the horizon. Dramatic cinematic sports photography, realistic lush field with mowed stripes and a tiny tan central cricket pitch and tiny distant cricket players, packed tiers of spectators, teal and blue tones, rich contrast. The main architectural interest, field and lights concentrated on right half. Left half naturally shadowy navy for overlaying white text later. Edge to edge photograph only, no text, no lettering, no logos, no watermarks, no graphic design.
