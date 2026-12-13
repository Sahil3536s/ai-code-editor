# CodeAnywhere — 4-Minute Project Demonstration Script

Target length: **3:30 – 4:30** | Pre-start: Postgres, Execution Worker (`:3002`), Spring Boot API (`:3001`), and Frontend (`:5173`) running with clean screen at `1280x800` (Dark theme).

---

### Step 1: Open CodeAnywhere (`0:00 – 0:20`)
- **Action:** Show the landing page (`http://localhost:5173`), point out the language cards (`Python`, `JavaScript`, `Java`, `C++`, `React`), light/dark toggle, and `Sign In`.
- **Narration:** *"This is CodeAnywhere, a full-stack online IDE and sandboxed code execution platform. The frontend is built with React 19, Vite, and Monaco Editor, backed by a Java 21 Spring Boot 3 API, PostgreSQL with Flyway migrations, and an isolated Docker execution worker."*

### Step 2: Register or Log In (`0:20 – 0:40`)
- **Action:** Click `Sign In`, register a demo user (or log in with a pre-created demo account), and enter the IDE via `Start Coding`.
- **Narration:** *"Authentication uses BCrypt password hashing and stateless HS256 JWT tokens. Once logged in, my workspace syncs directly with PostgreSQL under strict owner-only authorization."*

### Step 3: Create a Project (`0:40 – 0:55`)
- **Action:** In Explorer, type `AlgoDemo` in `New project...` and click `+` (`Create Project`). CodeAnywhere creates `AlgoDemo` alongside an initial starter file matching your active language (e.g., `main.js`).
- **Narration:** *"Let's create a new multi-file project called `AlgoDemo`. Notice it is immediately persisted to PostgreSQL and scoped to my user account."*

### Step 4: Create & Edit a File (`0:55 – 1:15`)
- **Action:** Type `Main.java` into `Add file (e.g. app.py)` and click `+` (`Add File`). Replace the starter Java code with a small `Scanner` program reading one line from `stdin` and greeting the user. Point out the `*` dirty indicator on the tab and the `Save *` button, then press `Ctrl+S` (or `Cmd+S`) to save `Main.java`.
- **Narration:** *"CodeAnywhere supports multi-file workspaces, editor tabs, unsaved-change tracking with `beforeunload` protection, and `Ctrl+S` / `Ctrl+Enter` shortcuts."*

### Step 5 & 7: Run Java Code + Standard Input (`1:15 – 1:45`)
- **Action:** Click `Stdin`, enter `Recruiter`, press `Ctrl+Enter` (or click `Run`). Point out `Success`, `🐳 Docker` badge, stdout `Hello, Recruiter!`, and execution duration.
- **Narration:** *"When I click Run with custom standard input, the Spring Boot API queues the request in a bounded thread pool and forwards it over an internal network to a separate `execution-worker` using a shared `X-Worker-Token`. The worker runs the code in an ephemeral container with `--network=none`, `--read-only`, `128m` memory, and non-root UID `65534`."*

### Step 6: Create & Run Python Code (`1:45 – 2:10`)
- **Action:** Add `calc.py` in `AlgoDemo` (`print([x*x for x in range(1, 6)])`), click `Run`, show Python output (`[1, 4, 9, 16, 25]`) and `🐳 Docker`.
- **Narration:** *"Each language uses its own pinned container runtime—Python 3.11, Java 21, Node 20, Deno TypeScript, GCC 12 C/C++, Go 1.19, Rust 1.84, Ruby 3.3, and PHP 8.3."*

### Step 8: Demonstrate a Compilation / Runtime Error (`2:10 – 2:30`)
- **Action:** In `calc.py`, write `print(1 / 0)` and click `Run` (or break syntax in `Main.java`). Show red `Error` badge, `ZeroDivisionError`, `[Error type: RUNTIME_ERROR]` (or `COMPILATION_ERROR`).
- **Narration:** *"Compilation and runtime failures are cleanly separated (`COMPILATION_ERROR` vs `RUNTIME_ERROR`) and returned immediately rather than silently masked or retried on external fallback."*

### Step 9 & 10: Switch Files, Save & Reopen After Refresh (`2:30 – 3:05`)
- **Action:** Switch between `Main.java` and `calc.py` tabs (showing preserved state), fix `calc.py`, ensure both files are saved (`Ctrl+S` / `Save *` cleared), press browser Refresh (`F5`), and show `AlgoDemo`, `Main.java`, and `calc.py` automatically restored cleanly.
- **Narration:** *"Switching tabs keeps unsaved drafts intact, and after saving and refreshing the browser, both session state and saved project files reload cleanly from PostgreSQL."*

### Step 11: Show Sandboxed React Preview (`3:05 – 3:35`)
- **Action:** Click `Back Home`, click `React`, click `Run`, and click `Increment` twice (`Count: 2`).
- **Narration:** *"For React and HTML/CSS/JS, CodeAnywhere executes entirely client-side inside an `<iframe sandbox="allow-scripts">` with zero calls to `/api/execute`, keeping browser previews interactive while isolated in an opaque origin so scripts cannot access parent `localStorage` tokens."*

### Step 12: Explain Architecture & Security Boundaries (`3:35 – 4:15`)
- **Action:** Briefly display `README.md` architecture diagram or summarize cleanly.
- **Narration:** *"To summarize the architecture: the public-facing Nginx + Spring Boot API tier has zero Docker socket access, PostgreSQL lives on an isolated internal network (`db-net`), and the execution worker lives on a separate `execution-net` with no DB, JWT, or Gemini secrets. For production scale beyond trusted testers, the next planned step is moving the execution worker onto its own dedicated VM using gVisor or Firecracker microVMs."*
