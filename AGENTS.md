# Agent guide

- Ask the owner about every architectural decision. Do not settle one yourself or write code that depends on an open one. Ask in small rounds, each with a recommendation and its tradeoffs.
- [`spec/design.md`](spec/design.md) is the approved design. What it lists as not decided is still open.
- Put the emphasis on look, polish and animation, efficiency and minimal code, performance and security.
- The version lives in `VERSION`. Raise its last number once per push to `main`, unless the owner names a major or exact version.
- The build on `main` tags each new version, as `v0.1.1`, and drafts its GitHub Release with the APK. Write the notes in `release-notes/<version>.md`, in the same pull request that raises the version. Publish a draft only after the owner approves it.
