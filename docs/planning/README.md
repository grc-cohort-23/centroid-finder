# Planning docs: index

Which plan is which, what state it is in, and which release it targets. Same file in both repos. Last updated 2026-12-03.

**Where plans live:** plans for features that don't exist yet are on the `next` branch only, so `main`'s docs always describe what `main` does. When a feature releases, its plan moves to "Done" here. How `next` and releases work: [`../BRANCHING.md`](../BRANCHING.md). Rules for agents: [`../../CLAUDE.md`](../../CLAUDE.md).

## Start here

- [`../../TASKS-next.md`](../../TASKS-next.md): **who does what**: every task assigned to Mason, Drew or the moderator list, with branch names and merge order.
- [`nextBacklog.md`](nextBacklog.md): **the task list and backlog** for everything after Wave 6, with the release map (`v0.7.0` to `v1.0.0`), feature flags, every task's PR title and dependencies, the idea backlog and open decisions.

## Future plans (on `next`)

| Doc | What it is | Status | Targets |
|---|---|---|---|
| [`multiModeTrackingPlan.md`](multiModeTrackingPlan.md) | Eight tracking modes (Color, Motion, Click to track, Faces, Objects, Cars, Animals, Bugs) on a Java hybrid with ONNX models; hosting without Supabase; GPU and WebGPU; Live mode and AR levels | Approved direction (Mason, 2026-12-01); tasks M-* | `v0.7.0` to `v0.9.0` |
| [`lidarDepthCapturePlan.md`](lidarDepthCapturePlan.md) | iPhone 14 Pro LiDAR depth capture, depth session bundle, `depth3d` mode, 3D viewer, Swift capture app, phone demo hosting | Proposed 2026-12-02; tasks D-*; open questions on a Mac and React Native | `v0.7.0` to `v0.9.0` |
| [`livestreamSessionReportApp.md`](livestreamSessionReportApp.md) | Phone app idea: live detection, event log, end-of-session report | Idea; its browser version is Live mode (M2-F4) | backlog I-2 |
| [`arNavigationPlan.md`](arNavigationPlan.md) | AR walking guide for visually impaired users; sessions, routing and AI endpoints; face blur; body cam redaction | Idea; separate project | backlog I-1, I-5, I-8 |
| [`hardwareAndStretchIdeas.md`](hardwareAndStretchIdeas.md) | Hardware we could link, stretch goals, moonshots, ethics | Brainstorm | backlog I-4, I-6, I-7, I-9 |

The originals of the last three are private Google Docs in Mason's Drive, and the living versions of the first two are Claude Docs linked at the top of each file. If a copy here and its original disagree, ask Mason which one is current, then update both repos.

## Current version (on `main`)

- `TASKS.md` (repo root): Wave 6, the version we are finishing. It becomes `v0.6.0`.
- Supabase removal (Mason, 2026-12-01): the decision is in `multiModeTrackingPlan.md` under "Hosting and data without Supabase"; the work is backend PR #26 and frontend PR #46.

## History

The other files in this folder (`humanImprovements.md`, `robotImprovements.md`, `priorityImprovements.md`, `ideas.md`, and in the backend also `goals.md`, `notes.md`, `options.md`, `plan.md`, `polish.md`, `serverPlan.md`) are earlier waves' plans, kept for grading. Don't plan new work from them.
