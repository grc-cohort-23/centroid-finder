# Branching, releases and versioning

Proposed 2026-12-03 for Mason (`sabinMas`) and Drew (`onjamm`) and both of our Claude Code agents. This file is the same in both repos (`onjamm/centroid-finder` and `sabinMas/centroid-finder-frontend`). Change both together. `CLAUDE.md` section 3 has the short version.

## The goal

**`main` is always a working, demoable app.** Anyone should be able to clone `main` of both repos at any moment, follow the README, and show the app to the professor without apologizing for anything. New, unfinished work (multi-mode tracking, LiDAR depth, live mode and the rest of `docs/planning/`) lives on a second long-lived branch, `next`, until it is good enough to demo. Then it goes to `main` in one reviewed release.

## Branches

| Branch | Lives | Branches from | Merges into | What goes there |
|---|---|---|---|---|
| `main` | forever | | | Only released code: release PRs from `next`, hotfixes, and docs-only PRs. Always demoable. |
| `next` | forever | `main` (created 2026-12-03) | `main`, through a release PR | The integration branch for the next version. Every new feature lands here first. |
| `<category>/<short-description>` | days, not weeks | latest `next` | `next` | One feature, fix or test change. Example: `feature/mode-catalog`, `tests/depth-bundle-reader`. |
| `hotfix/<short-description>` | hours | latest `main` | `main`, then merged back into `next` | A bug on `main` that would spoil a demo. |
| graded history branches | forever | | | Backend `server`, `video`, `video-agentic-approach`; frontend `onjamm-dev`, `sabinmas-dev`, and the Wave 3 to 6 task branches. Never delete or reuse them. `onjamm-dev` and `sabinmas-dev` are per-person branches from an early wave, not a shared dev branch: don't branch from them or PR into them. `next` is the only "dev" / new-implementations branch. |

### Finishing the version we are on (Wave 6)

Wave 6 is the current version, so its open PRs keep targeting `main` until it is done (for example the Supabase removal PRs, backend #26 and frontend #46, and the frontend README PR #44). When the last Wave 6 PR merges and the demo checklist below passes, we tag both repos `v0.6.0` and from then on `main` only takes releases, hotfixes and docs-only PRs. Until then, merge `main` into `next` after every Wave 6 merge (see "Keeping `next` up to date").

## Day-to-day rules

1. **Branch from `next`, PR into `next`.** Set the PR's base branch to `next` on GitHub; it defaults to `main`, so check it every time.
   ```sh
   git fetch origin
   git checkout -b feature/mode-catalog origin/next
   ```
2. **Keep feature branches short.** One task from `docs/planning/nextBacklog.md` per branch, merged within about a week. If a task is bigger than that, split it, and hide the unfinished part behind a feature flag (rule 5) instead of keeping a long branch.
3. **Merge `next` into your branch often**, at least after every PR that lands on `next` and before you open your PR. Merge, don't rebase, once anyone else has seen the branch.
   ```sh
   git fetch origin && git merge origin/next
   ```
4. **The partner approves and merges; nobody merges their own PR.** The partner squash-merges feature PRs into `next`. One commit per task keeps `next` readable and maps one-to-one to the PR list the professor gets.
5. **Feature flags for half-built work.** Code that is merged into `next` but not ready for a demo stays off by default, so `next` can be released at any time:
   - Backend: an env var `FEATURES` with a comma-separated list, for example `FEATURES=modes,depth3d`. Read it in `server/config.js`. A new route returns 404 and a new mode stays out of `GET /api/modes` while its flag is off.
   - Frontend: `VITE_FEATURES` with the same names, read in one helper in `src/lib/`. A new page, tab or mode card is not rendered while its flag is off.
   - Use the same flag names in both repos. Each flag gets a line in `docs/planning/nextBacklog.md` saying who owns it and when it can be removed. Remove the flag in the release that makes the feature permanent.
   - The flag helper itself is the first task on `next` (N-0 in the backlog). Until it exists, keep unfinished UI unreachable (no link to it) and unfinished routes unmounted.
6. **Contracts stay backward compatible on `next` too.** A request with no `mode` is still a color job with the same JAR arguments and the same `timestamp,x,y` CSV. New fields and routes are additive. If a change has to break a contract, both humans agree first and it is called out in the release notes.
7. **Cross-repo features merge backend first.** When a frontend change needs a new route, the backend PR into `next` merges first, then the frontend PR, so `next` of both repos always works together.
8. **CI runs on PRs into `next` and into `main`.** Both workflows list both branches. Never merge a red PR into either.

## Releases: `next` into `main`

A release is one PR per repo, from `next` into `main`, opened when a phase of the plan is demoable.

1. Run the **demo checklist** below on `next` of both repos together. Fix anything that fails on `next` first.
2. On a short branch from `next` (for example `release/v0.7.0`), PR into `next`: move the `Unreleased` entries in `CHANGELOG.md` under the new version and date, and bump `version` in `package.json` (frontend) and `server/package.json` (backend). Squash-merge it like any other PR.
3. Open the release PR from `next` into `main`, titled `Release: v0.7.0 <one-line summary>`, with the changelog section as its description and the filled-in demo checklist.
4. The other partner reviews it (LGTM) and **the other partner merges it**, never the author, with **"Create a merge commit", never squash**. A squash would make `main` and `next` look different to git, and every later release would conflict.
5. Merge the backend release first, then the frontend.
6. Tag the merge commit on `main` in both repos with the same tag and publish a GitHub Release from it with the changelog section as notes:
   ```sh
   git checkout main && git pull
   git tag -a v0.7.0 -m "v0.7.0: multi-mode tracking, phase 1"
   git push origin v0.7.0
   ```
   (or create the tag in the GitHub Releases page, targeting `main`).

### Version numbers

Both repos share one version number, because the app only works as a pair and the API is a contract between them. We use semantic versioning while the app is pre-1.0:

- `v0.MINOR.0`: a release from `next` (new features). The minor number counts releases: `v0.6.0` is the finished Wave 6 app, `v0.7.0` the next release, and so on.
- `v0.MINOR.PATCH`: a hotfix on `main`, for example `v0.6.1`.
- `v1.0.0`: whatever version we hand in as the final project, if we want that milestone.

A version bump in only one repo is fine for a hotfix that only touches that repo; the next release brings both back in step.

### CHANGELOG

Each repo has `CHANGELOG.md` in the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) style. Every PR into `next` or `main` that changes behavior adds one line under `## [Unreleased]` (Added, Changed, Fixed, Removed). Docs-only and test-only PRs may skip it. The release PR turns `Unreleased` into the version heading.

## Hotfixes

1. Branch `hotfix/<short-description>` from `main`, fix it with a test that failed before the fix, PR into `main` titled `Bug fix: ...`. The partner approves and merges it. The partner approves and merges it.
2. After it merges: tag a patch version (`v0.6.1`), add it to `CHANGELOG.md`, and publish a GitHub Release.
3. **Merge `main` back into `next` the same day** (next section), so the bug doesn't come back with the next release.

## Keeping `next` up to date

Whenever anything lands on `main` (a Wave 6 PR, a hotfix or a docs-only PR), bring it into `next` with a merge, through a PR so CI and the partner see it:

```sh
git fetch origin
git checkout -b sync/main-into-next origin/next
git merge origin/main          # resolve conflicts here, never on main
git push -u origin sync/main-into-next
# PR into next, titled "Other: merge main into next after <what landed>", approved and merged by the partner with "Create a merge commit"
```

Use a merge commit for this PR too, for the same reason as releases.

## Docs-only changes

`CLAUDE.md`, `docs/BRANCHING.md`, `CHANGELOG.md`, `README.md` fixes and similar docs that describe the *current* app may go straight to `main` through a normal PR that the partner approves and merges, then get merged into `next`. Plans for future work (`docs/planning/` files about features that don't exist yet) go to `next` only, so `main`'s docs always describe what `main` actually does.

## Branch protection (repo settings, to turn on once)

Settings, then Branches, then "Add branch ruleset" (or classic "Add rule"). The repo owner has to do this: Drew for `onjamm/centroid-finder`, Mason for `sabinMas/centroid-finder-frontend`.

| Setting | `main` | `next` |
|---|---|---|
| Require a pull request before merging | yes | yes |
| Required approvals | 1 (the other partner) | 1 |
| Require status checks to pass | backend: `Java processor tests (Maven)`, `Node server tests`; frontend: `Lint, unit tests, build and e2e` | same |
| Require branches to be up to date before merging | yes | no (too much churn) |
| Block force pushes | yes | yes |
| Restrict deletions | yes | yes |
| Allowed merge methods | merge commit (releases, syncs) and squash (hotfixes, docs) | squash (features) and merge commit (syncs, release prep) |

Leave "Include administrators" off so the owner can fix a broken setup, but don't bypass the rules for normal work. GitHub can't stop an author from clicking merge after the partner approves, so the "partner merges" rule is ours to keep: the author never merges their own PR. GitHub can't stop an author from clicking merge after the partner approves, so the "partner merges" rule is ours to keep: the author never merges their own PR.

## Demo checklist (must pass before `next` merges into `main`)

Run it on `next` of both repos together, from a fresh clone, following only the README. Copy it into the release PR and tick each line.

**Setup**
- [ ] CI is green on `next` in both repos.
- [ ] Fresh clone: `mvn -DskipTests package` in `processor/`, `npm ci` in `server/` and in the frontend, then `node index.js` and `npm run dev` start with no `.env` and no errors.
- [ ] Every feature flag that is still off is listed in the release notes as "not in this release"; the app with all flags off looks finished, with no dead links or placeholder pages.

**The core demo (the version we already promised must keep working)**
- [ ] The video list loads and shows thumbnails; upload a new video and it appears.
- [ ] Preview a video: the live binarized preview follows the color picker and threshold slider.
- [ ] Process `ball.mp4` with color `FF0000`, threshold `100`: the job reaches `done`, and the CSV matches the expected output from the processor's end-to-end test.
- [ ] Process the salamander video with the default color and threshold: the job reaches `done` and the trajectory looks right.
- [ ] CSV, JSON, TSV and trajectory PNG exports download and open.
- [ ] The jobs page lists this browser's jobs; a private window sees none of them.
- [ ] Metadata page, settings page and help page open with no console errors.
- [ ] The app is usable at phone width (about 390 px) and in dark mode.
- [ ] A bad input (wrong threshold, missing video) shows a readable error with a way to retry.

**What's new in this release**
- [ ] Each new feature in the changelog works end to end on the demo videos, from the UI, with no terminal commands.
- [ ] Old contracts still hold: a request with no `mode` runs a color job and writes the same `timestamp,x,y` CSV.
- [ ] `CHANGELOG.md` has the new version section and both `package.json` versions are bumped.
- [ ] README changes for the new features are written (README prose is human-written, so the owner writes these).
- [ ] Both partners have run through this list once on their own machine.

## Why this scheme, and what we chose not to do

- **Not plain trunk-based development** (everyone merges into `main` behind feature flags). It is what many teams use, but with two agents writing a lot of code quickly, a separate `next` branch is a cheaper safety net than perfect flag discipline, and it matches how we want to demo.
- **Not full Git Flow** (separate `develop`, `release/*` and `hotfix/*` branches with release freezes). `next` plays the role of `develop`; we skip long-lived release branches because a class project releases a few times, not continuously.
- **Merge commits for `next` into `main`, squash for features.** This keeps the per-task history the professor grades while letting git see that `main` and `next` share history.
- **One shared version for both repos**, because a frontend release only makes sense with the backend it was tested against.
