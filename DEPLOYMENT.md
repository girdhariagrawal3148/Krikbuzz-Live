# Put Krikbuzz Live online

Use one Render web service for the React app, Spring Boot API, WebSocket and simulator. MongoDB Atlas stores the match, users, predictions and chat. Groq handles hosted AI. The local MongoDB database, local Qwen weights and local accounts stay on your PC.

The repository already includes [Dockerfile](Dockerfile), [.dockerignore](.dockerignore) and [render.yaml](render.yaml). You do not need Docker on your PC for these steps. Render builds the container from the GitHub copy. The default Blueprint requests the free plan in Singapore. Check the plan and any charges on screen before confirming.

## 1. Send the code to GitHub

In VS Code, open the Krikbuzz Live folder. Choose Terminal → New Terminal. Run the commands in PowerShell, one at a time.

```powershell
git status --short
git remote -v
git branch --show-current
```

The project uses `main` and already has an `origin`. Check that it points to your Krikbuzz-Live repository. The next commands stage the app, tests, instructions and deployment files. Review the staged filenames before committing.

```powershell
git add .gitignore .dockerignore Dockerfile render.yaml DEPLOYMENT.md README.md pom.xml vite.config.js web/main.jsx src/main/java/live/krikbuzz src/test/java/live/krikbuzz tests/contract.test.mjs
git diff --cached --stat
git diff --cached --check
```

Leave out passwords, API keys, connection strings with credentials, `.env`, `.local`, `node_modules`, `target` and `dist`. If the review looks right, run the following.

```powershell
git commit -m "Improve cricket AI and prepare Krikbuzz for Render"
git push origin main
```

If Git asks for authentication, sign in with your GitHub account. Check the repository in your browser. You should see `Dockerfile` and `render.yaml` next to `pom.xml` on the main branch. A private repository works if you grant Render access to it.

## 2. Create the database in MongoDB Atlas

1. Sign in to [MongoDB Atlas](https://cloud.mongodb.com/). Create a project called **Krikbuzz**.
2. Open **Clusters** and click **Create** or **Build a Database**. Choose **Free** if available, select Singapore or a nearby region, name the cluster `krikbuzz`, and create it.
3. Under **Security → Database & Network Access → Database Users**, create a password-based database user called `krikbuzz_app`. Use a unique generated password and save it in your password manager. This account is used by Spring Boot. Your Atlas website password is separate.
4. Under specific database privileges, give this user the **readWrite** role on **krikbuzz** only. If Atlas offers a list of clusters, restrict the user to this cluster. No manual collection creation is needed. Spring creates the collections and indexes on first use.
5. Go to **Clusters → Connect → Drivers → Java**. Select the 5.x driver if prompted and copy the connection string. If the wizard requires an IP first, add only your current IP temporarily. You will add Render's outbound ranges in step 5.
6. In a private editor, replace the database username and password fields. Keep your actual host and the query options from Atlas. Put the database name `krikbuzz` between the slash after the host and the question mark. Remove angle brackets. The following is an example with placeholders.

```text
mongodb+srv://krikbuzz_app:ENCODED_PASSWORD@YOUR_CLUSTER.mongodb.net/krikbuzz?retryWrites=true&w=majority&appName=Krikbuzz
```

Encode reserved characters in the password portion only. For example, `@` becomes `%40`. Do not send your password to an online encoder. A long, randomly generated alphanumeric password avoids encoding issues. Keep the complete string private for **MONGODB_URI**.

[Atlas database users](https://www.mongodb.com/docs/atlas/security-add-mongodb-users/) · [Driver connection instructions](https://www.mongodb.com/docs/atlas/driver-connection/)

## 3. Get the hosted AI key

1. Visit [Groq API Keys](https://console.groq.com/keys) and sign in. Select the organization you want to use.
2. Choose **Create API Key**, name it `krikbuzz-render`, and copy it to your password manager. Use this as **LLM_API_KEY** in Render.
3. Confirm your account can use [openai/gpt-oss-20b](https://console.groq.com/docs/model/openai/gpt-oss-20b). Check your account's request and token limits. Keep the key private. Never paste it into a chat, GitHub file, screenshot or React code.

The hosted model can receive chat messages for moderation, supported questions and match facts. Tell testers to avoid private information. The app never needs users' account credentials for model requests.

## 4. Create the Render service

1. Sign in to [Render](https://dashboard.render.com/) with GitHub. Choose **New → Blueprint**. The Blueprint creates the Docker web service automatically. Create only one service for this match.
2. Connect the **Krikbuzz-Live** repository. If it is missing, grant the Render GitHub app access to that repository.
3. Choose branch `main`, give the Blueprint a name such as `krikbuzz`, and keep the default path `render.yaml`.
4. Supply the two secret values when prompted. Paste each value alone with no quotes, variable names or trailing backslashes.
5. Review the plan, service and region. Choose **Deploy Blueprint**. Open **krikbuzz-live** as soon as it appears, then do step 5 while the image builds.

| Render variable | Where the value comes from |
| --- | --- |
| MONGODB_URI | Private Atlas connection string from step 2 |
| SPRING_DATA_MONGODB_DATABASE | Optional explicit database name. Use `krikbuzz` for the demo. This overrides any name in the URI. If neither specifies a name, the app defaults to `krikbuzz`. |
| LLM_API_KEY | Private Groq key from step 3 |
| LLM_URL | Blueprint sets `https://api.groq.com/openai/v1/chat/completions` |
| LLM_MODEL | Blueprint sets `openai/gpt-oss-20b` |
| LLM_REUSE_STYLES | Blueprint sets `true` to conserve quota |
| SERVER_FORWARD_HEADERS_STRATEGY | Blueprint sets `framework` for the HTTPS proxy and WebSocket origin |
| PORT | Render supplies this automatically |
| ADMIN_EMAIL and ADMIN_PASSWORD | Optional pair for an admin who can manually advance the match |

For an admin, open the web service's **Environment** page and add both variables together. Use a fresh email that has never signed up as a fan and a unique random password of 16 to 72 ASCII characters. Save and redeploy. Log in through **Sign in** with those values. The simulator already runs automatically, so public demos need neither variable. Changing an environment variable later does not reset an existing admin password. Restrict admin credentials to the organizer.

[Render Blueprints](https://render.com/docs/infrastructure-as-code) · [Docker on Render](https://render.com/docs/docker)

## 5. Let Render reach Atlas

1. Open the Render **web service**, click **Connect → Outbound** and copy **all** the IP ranges displayed for your service.
2. In Atlas go to **Security → Database & Network Access → IP Access List → Add IP Address**. Add each range, including the slash and number, and label it `Render Singapore`. Wait until the entries are active. Avoid `0.0.0.0/0`, which allows connections from anywhere. Render's regional ranges are shared, so keep your database credentials private.
3. If you added your own temporary IP only for setup, remove that entry when finished.
4. Check **Render → Logs**. If the first deploy timed out before Atlas allowed the connection, choose **Manual Deploy → Deploy latest commit** once the entries are active.
5. Wait for **Live**. The logs should show Spring Boot starting and the server listening. Keep one running instance because the app has one simulator and an in-memory WebSocket hub.

[Find Render outbound IPs](https://render.com/docs/outbound-ip-addresses) · [Atlas IP access list](https://www.mongodb.com/docs/atlas/security/ip-access-list/)

## 6. Check the link and share it

Copy the HTTPS address displayed at the top of the **web service**. Render chooses the actual hostname. Share the homepage, never the dashboard or MongoDB URL.

1. Open the public link in a private browser window. Check that the score and commentary change without refreshing.
2. Append `/api/health` to the link. Expect `{"status":"ok"}`. The health response alone does not verify AI or the live feed.
3. Ask “Who is the top scorer?”, “How many runs has Rohit Sharma scored?” and “Who wins tomorrow?” Verify the first two against the scorecard and expect a refusal for the prediction. During the chase, try “What is the required run rate?”
4. Check Groq's usage dashboard and Render logs to verify requests reached the provider. The app also returns verified answers during model outages.
5. Open the same link on a phone using mobile data. Compare the score, sign up with a test fan account, send a harmless chat message and make a prediction before the next over. Check that both screens update.
6. To run the homepage and 50-client tests against your own deployment, use the real public URL below without a trailing slash. This sends traffic to the service. Use a synchronized computer clock. These two selected tests do not create accounts or chat messages.

```powershell
$env:BASE_URL = "https://YOUR-SERVICE.onrender.com"
node --test --test-name-pattern="homepage|fan-out" tests/contract.test.mjs
Remove-Item Env:BASE_URL
```

## Before sharing with judges

- **Always live.** [Render Free](https://render.com/docs/free) sleeps after 15 minutes without inbound traffic. The simulator pauses during sleep and resumes from MongoDB. For continuous play, change `plan: free` to a paid, always-on web plan such as `plan: starter` only after reviewing the price. Keep one instance.
- **AI budget.** A ball every 2.5 seconds means 34,560 deliveries a day. The Blueprint reuses a model-selected writing style per situation and outcome. Each line uses fresh score data. Questions and moderation still use individual calls. For a separate model request per live ball, set `LLM_REUSE_STYLES` to `"false"` in the Blueprint after checking [Groq limits](https://console.groq.com/docs/rate-limits) and cost. Plan for at least 24 calls per minute plus questions, moderation and recaps. A provider timeout or quota error activates verified local wording and a simpler moderation filter.
- **Storage.** [Atlas Free](https://www.mongodb.com/docs/atlas/reference/free-shared-limitations/) has a 0.5 GB storage limit. Every ball includes a scorecard, and replay retains the history. Monitor capacity in Atlas and upgrade or plan archival before it fills. The app does not delete old balls.
- **Repeated releases.** For code changes, commit and push to `main`. Check Render's deployment status after a push. For changes to Blueprint-managed settings, edit `render.yaml` and push. Change private credentials through **Environment** on the service.

## If something fails

| Symptom | What to check |
| --- | --- |
| GitHub has no Dockerfile | Verify the repository and branch and confirm the commit was pushed. |
| MongoDB authentication failed | Check the database user's password, URI encoding, cluster host and `/krikbuzz` database name. |
| Database name must not be empty | For an older build, open the Render service's **Environment** tab, add `SPRING_DATA_MONGODB_DATABASE` with value `krikbuzz`, then **Save and deploy**. The `appName` query option identifies the client application and does not select a database. |
| MongoDB connection timeout | Verify all Render outbound ranges are active in the right Atlas project. |
| Admin email already belongs to a fan | Remove both optional variables or use an unused admin email and a fresh password. |
| Model returns HTTP 401, 403 or 429 | Check the API key, model access and quota in Groq. |
| API works but page is blank | Verify the Docker build log includes Vite and Maven resource copying. Try a private window. |
| WebSocket cannot connect | Use the HTTPS homepage and the same host for the API and WebSocket. Verify the proxy setting in the Blueprint. |
