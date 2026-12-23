---
name: cherry-pick-sync
description: "Use when: synchronizing an OWLCMS release branch/worktree (dev69, dev70) by cherry-picking changes from another one, and creating the paired synchronization tags. Keywords: cherry-pick, cherrypick, sync, synchronization tag, devNN-sync, dev69 to dev70, dev70 to dev69, pull changes from another branch."
---

# Cherry-Pick Synchronization Between Release Branches

Synchronization is between dev69 and dev70. `owlcms_69` (dev69) is the main repository and `owlcms_70` (dev70) is a linked worktree of it, so both see the same branches and tags. Changes normally flow from dev69 to dev70 by selective cherry-picking; for a change going from dev70 back to dev69, follow the same steps with SOURCE and DESTINATION swapped. Each sync is recorded with a pair of annotated tags. Follow the `git-linked-worktree` skill for Git execution (unsandboxed, direct CLI).

The older branches (dev66, dev67, dev68) are in a separate repository, `owlcms_66`, and their local branches are not visible from here. If a change is ever needed from one of them, it must be pushed first, then fetched and picked from `origin/<branch>`.

## Tag Convention

For a sync from SOURCE (e.g. dev69) into DESTINATION (e.g. dev70) on date `YYYY-MM-DD`:

| Tag | Points at | Message |
| --- | --- | --- |
| `<DEST>-sync-YYYY-MM-DD` (e.g. `dev70-sync-2027-01-15`), on the source branch | source branch tip at sync time | `<SOURCE> synchronization point for <DEST> through <date>`; body lists applied, already-present, and skipped commits (with short hashes and reasons) |
| `<SOURCE>-sync-YYYY-MM-DD` (e.g. `dev69-sync-2027-01-15`), on the destination branch | destination tip after the cherry-picks | `<DEST> synced with selected <SOURCE> changes through <date>`; body summarizes what was applied and exclusions, and cross-references the source tag and its hash |

- The tag name carries the branch that the tag is a sync point *for* on the source side, and the branch it was synced *from* on the destination side. Check existing tags before choosing names.
- Several syncs on one day, in either direction, take a letter suffix: `-2027-01-15`, `-2027-01-15a`, `-2027-01-15b`.
- Tags are annotated (`git tag -a`).

## Workflow

1. Find the previous sync in this direction: `git tag --list '<DEST>-sync-*' --sort=creatordate`. This is the tag on the source branch; read what it recorded with `git tag -n99 <tag>`. Tag names do not say which branch they are on, and older tags come from syncs between dev68 and dev69, so keep only a tag whose message says `<SOURCE> synchronization point for <DEST>`. If there is none (first sync), start from the branch point: `git merge-base dev69 dev70`.
2. List candidate commits on the source since that point: `git log --oneline --reverse <previous-sync-tag-or-branch-point>..<SOURCE>` (the worktrees share the repository, so branches are visible from either one).
3. Classify every candidate:
   - **Apply**: functional fixes and features wanted in the destination.
   - **Already present**: equivalent change exists in the destination (compare with `git cherry` or by inspecting diffs); do not apply again.
   - **Skip**: managed translation commits (`translation4.csv` is maintained externally) and branch-specific release metadata (version bumps, release commits such as `Release 69.1.0`).
4. Present the classification to the user and wait for confirmation if anything is ambiguous.
5. Cherry-pick the "apply" commits in chronological order in the destination worktree. Resolve conflicts, then `git cherry-pick --continue`. Never stage anything outside the cherry-pick itself.
6. Validate in proportion to the change (Java diagnostics, shell syntax, focused tests per `run-maven-test`).
7. Create the two annotated tags with detailed messages (see convention). Use a `-F` file or multiple `-m` options to keep the message readable.
8. Confirm both worktrees are clean (`git status --short`).
9. Push only when the user asks, and push only the two tags: `git push origin <tag1> <tag2>`. Do not push branches. Verify with `git ls-remote --tags origin '<tag>*'`.

## Tag Creation Template

```bash
cd /Users/jflamy/git/owlcms_69 && git tag -a dev70-sync-2027-01-15 <source-tip> -m "dev69 synchronization point for dev70 through 2027-01-15" -m "Selected changes through dev69 <hash> (<subject>). Applied <hashes>. Already present: <hashes>. Skipped managed translation commits <hashes>; skipped branch-specific release commits <hashes>."
cd /Users/jflamy/git/owlcms_70 && git tag -a dev69-sync-2027-01-15 HEAD -m "dev70 synced with selected dev69 changes through 2027-01-15" -m "Applied <summary>. Source: dev70-sync-2027-01-15 at <hash>. Managed translations and branch-specific release metadata intentionally excluded."
```

Because tags are shared repository refs, they can be created from either worktree; the commit argument decides what they point at.

## Rules

- Invoking this skill authorizes the cherry-pick commits and the two sync tags. Push only when the user asks.
- Never `git add`/`git rm` outside what cherry-pick does.
- Do not use `--no-verify`, force pushes, or reset to work around conflicts.
- Do not modify `translation4.csv` as part of a sync.
