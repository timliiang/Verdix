<div align="center">

# 🎬 Verdix

**A full-stack movie ranking app. Log the films you watch, rank them head to head, and let AI roast your taste.**

### [▶ Live demo: verdix.tliang.dev](https://verdix.tliang.dev/)

[![CI](https://github.com/timliiang/Verdix/actions/workflows/ci.yml/badge.svg)](https://github.com/timliiang/Verdix/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.0-6DB33F?logo=springboot&logoColor=white)
![Spring AI](https://img.shields.io/badge/Spring_AI-2.0-6DB33F?logo=spring&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![React](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-6-3178C6?logo=typescript&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS-4-06B6D4?logo=tailwindcss&logoColor=white)
![License](https://img.shields.io/badge/License-Apache_2.0-blue)

</div>

<p align="center">
  <a href="docs/images/home.webp"><img src="docs/images/home.webp" alt="Verdix home page: the film at the top of the box office and a row of films in cinemas now" width="680"></a>
</p>

---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Architecture](#architecture)
- [Getting Started](#getting-started)
- [API Reference](#api-reference)
- [Testing](#testing)
- [Deployment](#deployment)
- [Project Structure](#project-structure)
- [Roadmap](#roadmap)
- [License](#license)

---

## Overview

Verdix is a social movie log with a ranking system inspired by the food app Beli. Instead of picking a number out of thin air, you say whether you liked a film, thought it was fine, or didn't like it, then answer a few "which did you like more?" questions against films you've already ranked. Verdix binary-searches your list to find the new film's exact place, and every score on a 0 to 10 scale comes from that position.

The catalog comes from [The Movie Database (TMDB)](https://www.themoviedb.org/). On top of your ranked list sit five AI features that read your own reviews and comparisons: a Spotify-Wrapped-style roast, explanations of why a film sits where it does, a tiebreaker for close calls, a movie night picker, and a "which character are you?" match.

The project has two parts:

- A **Spring Boot REST API**: stateless JWT auth, reviews and rankings, profiles and settings, a cached TMDB proxy, and the AI features through Spring AI with a swappable provider (Claude by default, or OpenAI or Gemini).
- A **React + TypeScript single-page app** built with Vite and Tailwind CSS, with light and dark themes and accessibility settings.

In production both parts ship as **one Docker image** on [Render](https://render.com/), deployed automatically once GitHub Actions has passed on `main`. Try it at **[verdix.tliang.dev](https://verdix.tliang.dev/)**. It runs on a free instance that sleeps when idle, so the first visit can take about a minute to wake up.

## Features

### Ranking and reviews

<a href="docs/images/ranking-head-to-head.webp"><img src="docs/images/ranking-head-to-head.webp" alt="The review dialog asking which of two films you liked more" width="380" align="right"></a>

- **Beli-style ranking.** Pick a tier (liked / fine / didn't like), then compare the new film against your ranked films. A binary search keeps it to a handful of questions, even with a long list. "Too close to call" and undo are there when you need them.
- **Derived scores.** A film's score comes from its position within its tier, so the list and the numbers always agree. Re-ranking one film rescores the rest of its tier.
- **Watch diary.** Each review records when and where you watched, who with (private), tags, and your words. Rewatches add a new watch and re-rank the film, keeping the history.
- **Your reviews (`/reviews`).** Your full list, favourite first, re-sortable.

<br clear="right">

### Browsing

<a href="docs/images/catalog.webp"><img src="docs/images/catalog.webp" alt="The catalog of popular films with list tabs, sorting and filters" width="380" align="right"></a>

- **Catalog (`/movies`).** Discover and filter films by genre and decade. Public, no account needed.
- **Film pages (`/movies/:id`).** Overview, trailers, cast and crew, artwork, where to watch, similar films, and every member's review.
- **Search** from the nav, with live results.

<br clear="right">

### People

<a href="docs/images/profile.webp"><img src="docs/images/profile.webp" alt="A profile with stats, favourite film and the AI feature cards" width="380" align="right"></a>

- **Profiles (`/u/:username`).** Stats, favourite film, taste breakdowns by genre and decade, and the member's reviews with filters. Profile pictures can be uploaded.
- **Settings (`/settings`).** Account, email and password, privacy (private profile, hide your name on film pages), appearance (theme, text size, reduced motion, higher contrast), a data export, and account deletion.

<br clear="right">

### AI features
All signed-in only, computed from your own ranked list, and labelled as AI-generated wherever they appear.

<table>
  <tr>
    <th width="22%">Feature</th>
    <th>What it does</th>
    <th width="34%">Preview</th>
  </tr>
  <tr>
    <td><b>Wrapped</b><br><sub><code>/wrapped</code></sub></td>
    <td>Full-screen story slides roasting a month or year of your watching, ending with a persona. Tap, swipe, arrow keys or buttons; hold to pause. Shareable.</td>
    <td><a href="docs/images/ai-wrapped-story.webp"><img src="docs/images/ai-wrapped-story.webp" alt="A Wrapped story slide" width="260"></a></td>
  </tr>
  <tr>
    <td><b>Rank explanation</b><br><sub>"Why here?" on your ranked films</sub></td>
    <td>A drawer explaining a film's place, with quoted evidence from your own reviews and a confidence level.</td>
    <td><a href="docs/images/ai-rank-explanation.webp"><img src="docs/images/ai-rank-explanation.webp" alt="The Why here drawer explaining a film's rank with quoted evidence" width="260"></a></td>
  </tr>
  <tr>
    <td><b>Tiebreaker</b><br><sub>"Can't decide?" in the head-to-head</sub></td>
    <td>One question that might separate two films. It never answers for you.</td>
    <td><a href="docs/images/ai-tiebreaker.webp"><img src="docs/images/ai-tiebreaker.webp" alt="The tiebreaker question card between two films" width="260"></a></td>
  </tr>
  <tr>
    <td><b>Movie night</b><br><sub><code>/movie-night</code></sub></td>
    <td>Pick a film nobody has logged, with an optional runtime limit and mood, a pitch per person and two backups.</td>
    <td><a href="docs/images/ai-movie-night.webp"><img src="docs/images/ai-movie-night.webp" alt="Movie night: the form beside tonight's pick and a pitch" width="260"></a></td>
  </tr>
  <tr>
    <td><b>Character match</b><br><sub><code>/character-match</code></sub></td>
    <td>Which film character you are, revealed with three shared traits and a runner-up.</td>
    <td><a href="docs/images/ai-character-match.webp"><img src="docs/images/ai-character-match.webp" alt="Character match reveal: you are Louise Banks in Arrival" width="260"></a></td>
  </tr>
</table>

Behind them:
- **Grounded answers.** Every answer is checked against your data before it's returned (films must be real ones from your list or the candidate pool), with one corrective retry and a clear error after that.
- **Native structured output.** The model returns JSON constrained to each answer's schema; the frontend validates every response again with Zod.
- **Caching and rate limiting.** Answers are cached in Postgres by a hash of the data they were built from, so they regenerate only when your rankings change. Requests are limited per user per hour (`429` with `Retry-After`).
- **Friendly failure states.** Not enough ranked films (`422`), rate limited (`429`, with when to retry), and model errors each get their own screen, never raw error text.

### On your phone

Every screen is built mobile-first. Wrapped plays as a full-screen story you can tap, swipe or hold to pause.

<p align="center">
  <a href="docs/images/mobile-wrapped.webp"><img src="docs/images/mobile-wrapped.webp" alt="A Wrapped slide on a phone" width="170"></a>
  <a href="docs/images/mobile-wrapped-persona.webp"><img src="docs/images/mobile-wrapped-persona.webp" alt="The Wrapped persona slide on a phone with share and replay" width="170"></a>
  <a href="docs/images/mobile-film-page.webp"><img src="docs/images/mobile-film-page.webp" alt="A film page on a phone" width="170"></a>
</p>

<details>
<summary><b>More screens</b>: your ranked list, a film page and the Wrapped cover</summary>
<br>
<p align="center">
  <a href="docs/images/your-reviews.webp"><img src="docs/images/your-reviews.webp" alt="Your reviews: a ranked list with scores, watch details and tags" width="300"></a>
  <a href="docs/images/film-page.webp"><img src="docs/images/film-page.webp" alt="A film page with poster, trailer button, your review actions and the Verdix score" width="300"></a>
  <a href="docs/images/ai-wrapped-cover.webp"><img src="docs/images/ai-wrapped-cover.webp" alt="The Wrapped page: pick a period, then play your roast" width="300"></a>
</p>
</details>

### Under the hood
- **JWT authentication** with a custom `OncePerRequestFilter`. No server-side sessions; BCrypt password hashing.
- **Ownership checks.** Only a review's author can edit or delete it; others get `403`.
- **Bean Validation** on every request, and a global `@RestControllerAdvice` turning exceptions into consistent JSON errors.
- **Caching** of TMDB data (Caffeine in memory, plus a local movies table) to keep external calls down.
- **Swagger UI** via springdoc-openapi, with Bearer-token support.
- **Frontend data layer** on TanStack Query: caching, retries for network and server errors only, and targeted invalidation after every write.
- **Accessible UI.** Keyboard reachable throughout, visible focus, native `<dialog>` for modals and drawers (focus trap and return), and motion that respects `prefers-reduced-motion` and the in-app setting.
- **CI/CD.** GitHub Actions tests, lints and builds every pull request and push; Render deploys `main` only after those checks pass. The whole setup is code: [`ci.yml`](.github/workflows/ci.yml), [`Dockerfile`](Dockerfile), [`render.yaml`](render.yaml).

## Tech Stack

| Layer | Technologies |
|---|---|
| **Backend** | Java 21, Spring Boot 4, Spring Security, Spring Data JPA / Hibernate, Spring AI 2.0, JJWT, Caffeine, Lombok |
| **AI providers** | Anthropic Claude (default, `claude-haiku-5-5`), OpenAI, Google Gemini |
| **Database** | PostgreSQL 18 (Docker locally, Render Postgres in production), H2 (in-memory, for tests) |
| **Frontend** | React 19, TypeScript, Vite, Tailwind CSS 4, React Router 7, TanStack Query 5, React Hook Form, Zod 4, Axios, Motion, Lucide icons |
| **API docs** | springdoc-openapi / Swagger UI |
| **Testing** | JUnit 5, Mockito, Spring MockMvc, Spring Security Test |
| **Tooling** | Gradle, Docker (multi-stage build), Docker Compose, ESLint |
| **CI/CD and hosting** | GitHub Actions, Render (Docker web service + PostgreSQL, defined in a Blueprint) |
| **External APIs** | TMDB API v3, an AI provider API |

## Architecture

```mermaid
flowchart LR
    U[Browser] -->|HTTP| FE[React SPA<br/>Vite :5173]
    FE -->|REST + JWT| API[Spring Boot API<br/>:8080]
    API --> SEC[JWT Auth Filter]
    SEC --> C[Controllers]
    C --> S[Services]
    S --> R[JPA Repositories]
    R --> DB[(PostgreSQL)]
    S -->|cache miss| TMDB[TMDB API]
    S --> GW[AI Gateway]
    GW -->|cache hit| DB
    GW -->|Spring AI| LLM[Claude / OpenAI / Gemini]
```

The diagram shows local development, where Vite serves the frontend. **In production** there is a single server: the React build is packed into the Spring Boot jar and served from the same origin as the API, so there is no CORS. Spring answers `/api/**` itself, serves the built files, and returns `index.html` for client-side routes like `/movies/550` so that refreshing a page or opening a shared link works (`SpaWebConfig`).

The backend is organized **by feature** (`movie`, `review`, `profile`, `settings`, `user`, `security`, `ai`) rather than by technical layer. Each package holds its own controller, service, repository and DTOs.

**Ranking flow.** The review dialog fetches the member's films in the chosen tier (`GET /api/users/me/rankings?tier=`), runs the head-to-head binary search in the browser, and posts the review with its final position. The backend inserts it there and rescores the tier.

**AI flow.** Each feature service builds a prompt from the member's ranked list (`PromptContextBuilder`), then hands it to `AiGateway`, which:

1. returns a cached answer if one exists for the same data;
2. checks the per-user rate limit;
3. calls the model through the active `AiProvider` with native structured output;
4. validates the answer against the member's data, retrying once with a correction if it fails;
5. caches and returns it.

`AiProvider` hides each vendor's quirks (Claude rejects `temperature` and uses `effort` instead, for example), so switching vendor is one environment variable.

---

## Getting Started

### Prerequisites

| Tool | Version | Notes |
|---|---|---|
| [JDK](https://adoptium.net/) | 21 | Gradle uses a toolchain, so JDK 21 must be installed |
| [Node.js](https://nodejs.org/) | 20+ | Includes npm |
| [Docker Desktop](https://www.docker.com/products/docker-desktop/) | Latest | Runs PostgreSQL |
| TMDB API key | | Free. Create an account, then **Settings > API** and copy the **API Read Access Token** |
| AI API key | | Optional. Only needed for the AI features: an [Anthropic](https://console.anthropic.com/) key by default |

### 1. Clone the repository

```bash
git clone https://github.com/timliiang/Verdix.git
cd Verdix
```

### 2. Configure the backend

```bash
cp backend/.env.example backend/.env
```

```properties
POSTGRES_USER=postgres
POSTGRES_PASSWORD=choose_a_password
POSTGRES_DB=movie_review_app

JWT_SECRET=<64+ character hex string>   # openssl rand -hex 32
JWT_EXPIRATION=900000                   # token lifetime in ms

TMDB_READ_ACCESS_TOKEN=<your TMDB read access token>
TMDB_BASE_URL=https://api.themoviedb.org/3/

# AI features. AI_PROVIDER: anthropic (default) | openai | google-genai | none
AI_PROVIDER=anthropic
ANTHROPIC_API_KEY=<your key>            # only the active provider needs a key
OPENAI_API_KEY=
GEMINI_API_KEY=
```

Docker Compose and Spring Boot both read `backend/.env` (Spring imports it from its working directory, so start the app from inside `backend/`).

Without an AI key everything else works; the AI endpoints answer `503` and the AI screens show their error state. To try the AI screens without a key, use the frontend's mock mode (below). The default Claude model can be changed with `ANTHROPIC_MODEL`.

### 3. Start the database

```bash
docker compose up -d db
```

PostgreSQL 18 runs on `localhost:5432`, with data in a named volume (`db-data`) that survives restarts.

### 4. Run the backend

```bash
cd backend
./gradlew bootRun        # macOS / Linux
gradlew.bat bootRun      # Windows
```

The API runs on **http://localhost:8080**. Hibernate creates and updates the tables on start (`ddl-auto=update`). Swagger UI is at **http://localhost:8080/swagger-ui.html**.

### 5. Run the frontend

```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

`frontend/.env`:

```properties
# Either call the API directly...
VITE_API_BASE_URL=http://localhost:8080
# ...or leave that empty and let Vite proxy /api to the backend:
API_PROXY_TARGET=http://localhost:8080

# Optional: true makes the AI screens answer from fixtures (src/api/aiMocks.ts) instead of the model.
VITE_AI_MOCK=
```

Open **http://localhost:5173**.

**AI mock mode.** With `VITE_AI_MOCK=true`, the five AI features answer from built-in fixtures after a short delay: free, offline-friendly, and no API key needed (sign-in and films still use the real backend). Add `?aiMock=empty`, `limit`, `error` or `slow` to an AI page's URL to see its not-enough-data, rate-limited, error or slow-loading state.

### Troubleshooting

| Problem | Fix |
|---|---|
| `Could not resolve placeholder 'POSTGRES_USER'` | Spring can't find `.env`. Check `backend/.env` exists and that you started the app from inside `backend/`. |
| `database "movie_review_app" does not exist` | `POSTGRES_DB` changed after the volume was created. Run `docker compose down -v` to wipe it and start again. |
| Port `5432` already in use | A local PostgreSQL is running. Stop it, or change the host port in `docker-compose.yml` and set `DB_PORT`. |
| `401 Unauthorized` | Only auth, the public catalog/film pages, avatars and Swagger are open; everything else needs a `Bearer` token. |
| AI features show "Our critic walked out" | No AI key is set, or the provider is down. Check `AI_PROVIDER` and its key, or use `VITE_AI_MOCK=true`. |
| CORS errors in the browser | The API only allows `http://localhost:5173`. Run Vite on its default port, or use the proxy. |

---

## API Reference

Public without a token: `/api/auth/**`, `GET /api/movies/discover|search|genres`, `GET /api/movies/{tmdbId}/details|reviews`, avatar images, and the Swagger docs. Everything else needs `Authorization: Bearer <token>`.

### Auth
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/auth/register` | Create an account and receive a JWT |
| `POST` | `/api/auth/login` | Log in and receive a JWT |

### Movies
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/movies/discover` | Browse the catalog (genre, decade, sort, page) |
| `GET` | `/api/movies/search?query=&page=` | Search TMDB |
| `GET` | `/api/movies/genres` | Genre list for filters |
| `GET` | `/api/movies/{tmdbId}/details` | Full film page data |
| `GET` | `/api/movies/{tmdbId}/reviews` | A film's reviews (paginated) |
| `GET` | `/api/movies/{id}` | Stored movie (fetched from TMDB on first request) |
| `GET` | `/api/movies` | List stored movies (paginated) |

### Reviews and rankings
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/reviews` | Create a review at a ranked position |
| `GET` | `/api/reviews/mine?tmdbId=` | Your review of a film, with its watch history |
| `PUT` | `/api/reviews/{id}` | Edit a review (author only) |
| `POST` | `/api/reviews/{id}/rewatch` | Log a rewatch and re-rank |
| `DELETE` | `/api/reviews/{id}` | Delete a review (author only) |
| `GET` | `/api/reviews/user/{userId}` | A user's reviews (paginated) |
| `GET` | `/api/reviews/movie/{movieId}` | A movie's reviews (paginated) |
| `GET` | `/api/users/me/reviews` | Your reviews, sortable |
| `GET` | `/api/users/me/rankings?tier=` | Your ranked films in one tier |

### Profiles and users
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/profiles/{username}` | A member's profile and stats |
| `GET` | `/api/profiles/{username}/reviews` | A member's reviews, filterable |
| `GET` | `/api/users/me` | The signed-in user |
| `GET` | `/api/users/{id}` | A user's public details |
| `PUT` / `DELETE` | `/api/users/me/avatar` | Upload or remove your profile picture |
| `PUT` / `DELETE` | `/api/users/me/favourite` | Set or clear your favourite film |

### Settings
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/users/me/settings` | All your settings |
| `PUT` | `/api/users/me/account` | Display name and account details |
| `PUT` | `/api/users/me/email` | Change email |
| `PUT` | `/api/users/me/password` | Change password |
| `PUT` | `/api/users/me/preferences` | Appearance and accessibility |
| `PUT` | `/api/users/me/privacy` | Privacy options |
| `GET` | `/api/users/me/export` | Download your data as JSON |
| `DELETE` | `/api/users/me` | Delete your account (password required) |

### AI
| Method | Endpoint | Description | Needs |
|---|---|---|---|
| `GET` | `/api/ai/taste-roast?period=2026-11` | Wrapped for a month (`YYYY-MM`) or year (`YYYY`) | 5 films in the period |
| `GET` | `/api/ai/rank-explanation/{tmdbId}` | Why a film sits where it does | 3 ranked films |
| `POST` | `/api/ai/tiebreaker` | A question to separate two films (`{movieAId, movieBId}`, TMDB ids) | 1 ranked film |
| `POST` | `/api/ai/movie-night` | A pick for tonight (`{participantUserIds?, maxRuntime?, mood?}`) | 3 ranked films per person |
| `GET` | `/api/ai/character-match` | Which film character you are | 5 ranked films |

AI errors: `422` not enough ranked films (the message says how many), `429` rate limited with `Retry-After` in seconds, `404` film not on your list, `403` a movie night guest you can't see, `502` the model's answer failed validation twice, `503` no provider configured or the provider is unavailable.

<details>
<summary><b>Example: rank a new film</b></summary>

```http
POST /api/reviews
Authorization: Bearer eyJhbGciOi...
Content-Type: application/json

{
  "tmdbId": 27205,
  "tier": "LIKED",
  "position": 2,
  "watch": {
    "watchedDate": "2026-11-20",
    "platform": "theater",
    "watchedWith": "Sam",
    "reviewText": "A dream within a dream, and it still holds up.",
    "tags": ["mind-bending", "rewatchable"]
  }
}
```

`position` is the 0-based place within the tier, found by the head-to-head comparisons. The score is derived from it.
</details>

---

## Testing

Backend tests run against an in-memory **H2** database with a test JWT secret and every AI model disabled (AI calls are faked), so they need no Docker, `.env`, TMDB key or AI key.

```bash
cd backend
./gradlew test
```

| Area | What it covers |
|---|---|
| `security` | Registration, login, validation, `401` handling for protected and AI routes, and the public frontend shell (deep links get the app, unknown `/api` paths stay closed) |
| `review` | Ranking and scoring, CRUD, rewatches, ownership, your-reviews sorting (unit and integration) |
| `movie` | TMDB caching, catalog and film page mapping |
| `profile`, `settings` | Profiles, privacy, appearance, export, account deletion |
| `ai` | Prompt building, the gateway (cache, rate limit, validation, retry), each feature service, the controller's error mapping, and a check that every answer schema is self-contained |

Frontend checks:

```bash
cd frontend
npm run lint
npm run build      # type-checks with tsc, then bundles
```

GitHub Actions runs all of these on every pull request and every push to `main` (see [Deployment](#deployment)).

---

## Deployment

The live site at **[verdix.tliang.dev](https://verdix.tliang.dev/)** is deployed by this pipeline:

```mermaid
flowchart LR
    P[Push or PR] --> GA{GitHub Actions}
    GA --> B[Backend tests<br/>./gradlew test]
    GA --> F[Frontend lint and build<br/>npm ci, lint, build]
    GA --> D[Docker image builds<br/>docker build]
    B & F & D -->|all pass on main| R[Render builds<br/>the Dockerfile]
    R --> W[verdix web service]
    W --> PG[(Render Postgres)]
```

### Continuous integration

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs three jobs in parallel. None of them needs a secret.

| Check | What it proves |
|---|---|
| **Backend tests** | `./gradlew test` on JDK 21 (H2, AI models off). The HTML test report is uploaded if anything fails. |
| **Frontend lint and build** | `npm ci`, ESLint, then `tsc -b` and `vite build` on Node 22 |
| **Docker image builds** | The production `Dockerfile` still builds (built, never pushed), so a broken image fails here instead of in a deploy |

### Continuous deployment

Render deploys a new commit on `main` **only after all three checks pass on it** (`autoDeployTrigger: checksPass` in [`render.yaml`](render.yaml)). GitHub holds no Render credentials and has no deploy step: the checks are the gate.

### The Docker image

The root [`Dockerfile`](Dockerfile) has three stages, and only the last one ships:

1. **Node** builds the React app into static files.
2. **JDK** builds the Spring Boot jar with that build inside it as static resources.
3. **JRE** runs the jar as a non-root user, with the heap sized to the container's memory.

[`docker-entrypoint.sh`](docker-entrypoint.sh) converts the host's `postgresql://user:pass@host:port/db` URL into the JDBC URL Spring expects, then starts Java. To build and run it locally:

```bash
docker build -t verdix .
docker run -p 8080:8080 --env-file backend/.env -e DB_HOST=host.docker.internal verdix
```

### Hosting on Render

[`render.yaml`](render.yaml) is a Render **Blueprint**: it defines the web service and its PostgreSQL database, and connects them. To set up your own copy:

1. In the Render Dashboard choose **New > Blueprint** and pick your fork.
2. Enter the values it asks for. They are kept in Render, never in the repo:

   | Variable | Value |
   |---|---|
   | `JWT_SECRET` | A **hex** string: `openssl rand -hex 32` |
   | `TMDB_READ_ACCESS_TOKEN` | Your TMDB read access token |
   | `ANTHROPIC_API_KEY` | Your Anthropic key (or leave it empty: the AI features then answer `503`) |

3. Optionally, add a custom domain under the web service's **Settings > Custom Domains** and point your DNS at it.

Database credentials are wired in by the Blueprint, and Hibernate creates the tables on first start.

**Free tier limits.** The web service sleeps after 15 minutes without traffic (about a minute to wake up), and a free Render database expires 30 days after creation. The container's disk is not persistent, so uploaded profile pictures are lost on each deploy or restart until they move to object storage.

---

## Project Structure

```
.
├── .github/workflows/ci.yml         # CI: backend tests, frontend lint/build, Docker build
├── backend/                         # Spring Boot REST API
│   └── src/main/java/io/github/timliiang/
│       ├── ai/                      # AI features
│       │   ├── config/              # AiProvider + Claude / OpenAI / Gemini implementations
│       │   ├── context/             # Loads a member's taste data, builds prompt context
│       │   ├── service/             # AiGateway and one service per feature
│       │   ├── cache/, ratelimit/   # Cached answers (Postgres), per-user limits
│       │   └── controller/, dto/    # /api/ai endpoints and answer types
│       ├── common/                  # CORS, caching, serving the SPA, global exception handling
│       ├── movie/                   # Movies, catalog, film pages, TMDB client
│       ├── profile/                 # Public profiles, avatar, favourite film
│       ├── review/                  # Reviews, watches, tiers and ranking
│       ├── security/                # JWT provider/filter, auth endpoints, security config
│       ├── settings/                # Account, privacy, appearance, export, deletion
│       └── user/                    # Users and visibility rules
│   └── src/main/resources/prompts/  # AI prompt templates
├── frontend/                        # React + TypeScript SPA
│   └── src/
│       ├── api/                     # Axios instance, API calls, AI client + mocks
│       ├── components/
│       │   ├── ai/                  # AI hooks, shared states, Wrapped player, drawers
│       │   ├── ranking/             # Tier picker, head-to-head, binary search
│       │   └── ...                  # catalog, movie, profile, reviews, settings, ui
│       ├── context/                 # AuthProvider and useAuth (session state)
│       ├── lib/                     # Query client and keys, formatting, appearance
│       ├── pages/                   # Route-level pages
│       ├── schemas/                 # Zod schemas (forms and AI responses)
│       └── types/                   # Shared TypeScript types
├── docs/images/                     # README screenshots
├── DESIGN.md                        # Design system reference
├── Dockerfile                       # Production image: frontend + backend in one container
├── docker-entrypoint.sh             # Container start-up (database URL -> JDBC URL)
├── docker-compose.yml               # PostgreSQL service for local development
└── render.yaml                      # Render Blueprint: web service + database
```

---

## Roadmap

Done:
- [x] Live home page, catalog and film pages
- [x] Beli-style ranking with head-to-head comparisons
- [x] Profiles, settings, privacy and accessibility options
- [x] AI features: Wrapped, rank explanations, tiebreaker, movie night, character match
- [x] CI with GitHub Actions (backend tests, frontend lint and build, Docker build)
- [x] Docker image and cloud deployment on Render, live at [verdix.tliang.dev](https://verdix.tliang.dev/)

Next:
- [ ] Follow other users and a personalized activity feed
- [ ] Group movie nights with friends (the API accepts participants; visibility is self-only until follows exist)
- [ ] Watchlist
- [ ] Comments on reviews
- [ ] Run the full stack locally with Docker Compose (the app image plus the database)
- [ ] Database migrations with Flyway
- [ ] Persistent storage for profile pictures (object storage such as S3 or R2)

## License

Distributed under the Apache 2.0 License. See [`LICENSE`](LICENSE) for details.

---

<div align="center">

*This product uses the TMDB API but is not endorsed or certified by TMDB.*

</div>
