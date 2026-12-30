# Wayfinder development

Work directly on `main` unless the user requests a different workflow. For each completed change, run the relevant checks, review the diff, stage the intended files, and commit the change separately. Use a single public build for all features. Keep local game data, credentials, and generated builds out of Git.

Push each completed commit to `origin/main` in the public `CommanderAstern/minebounds-wayfinder` repository. Verify that GitHub's main branch matches the local commit before reporting completion. Preserve existing history and report any push failure.

This workstation has a local post-commit hook that pushes commits on `main`. Other clones need an explicit push. If the user requests a local-only commit, set `WAYFINDER_SKIP_PUSH=1` for that commit.
