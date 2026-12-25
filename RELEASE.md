# Release Process (owlcms4)

This repo uses a GitHub Actions workflow ([.github/workflows/release.yaml](.github/workflows/release.yaml)) to build OWLCMS and create a GitHub Release.

The workflow pushes release documentation, `version.txt`, and the release tag to the target
stable or prerelease repository, and pushes only the release tag back to the source repository
(no files or commits are pushed back to the source branch).

## Prerelease builds (alpha/beta/rc)

Prerelease builds are the usual flow.

### 1) Start from a clean branch

- Checkout your prerelease branch.
- Ensure your working tree is clean.
- Pull the latest changes and tags.

### 2) Commit and push the tracker sources

`release.sh` makes the tracker delivered with owlcms from the current sources, and commits it in `owlcms/tracker`. It stops if
the tracker or tracker-core has changes that are not committed or not pushed.

The tracker and tracker-core do not need a release of their own. After the release, the commits delivered with it are tagged
`owlcms-<revision>` in both repositories.

### 3) Set the new revision

Edit `release.sh` and update the default revision on line 2 to the new semver prerelease, e.g.:

- `64.0.0-rc08`

### 4) Update release notes sources (if needed)

Edit the maintained notes in:

- `src/main/markdown/ReleaseNotes.md`

Optionally update the prefix pages (used for alpha/beta/rc/final headers):

- `src/main/markdown/alpha.md`
- `src/main/markdown/beta.md`
- `src/main/markdown/rc.md`
- `src/main/markdown/release.md`

Do **not** manually edit a root `ReleaseNotes.md` for a release; the workflow assembles the
release notes from `src/main/markdown/*` during the build.

### 5) Commit your changes

Commit your edits on the prerelease branch.

### 6) Run the release script

Run from the repo root:

```bash
./release.sh
```

The script will:

- (by default) commit + push the release-note source files and `release.sh` (so the workflow builds exactly what you have)
- trigger the GitHub Actions workflow on the **current branch**
- wait for completion
- on success, `git fetch --tags origin` retrieves the new release tag

## Main release (stable)

A stable release should be cut from the main/stable branch IMMEDIATELY AFTER doing a last prerelease branch

Suggested flow:

1. Update the release notes - clean up -rcXX from the version numbers, put the routine fixes at the bottom of the list
2. Run the following script that will switch to main (creating it if needed), push everything, and come back to dev.

```bash
./scripts/mainRelease.sh
```


## Requirements

- GitHub CLI (`gh`) installed and authenticated.
- Permission to trigger workflows and push commits/tags to the repo.
