# Releasing

Releases are built and published by `.github/workflows/release.yml`, which calls the
shared release workflow in [WBMJunior-Minecraft/mod-workflows](https://github.com/WBMJunior-Minecraft/mod-workflows).

## Once: the Modrinth project and token

1. The Modrinth project `ask-why` has to exist before the first release. The workflow
   uploads versions to it; it doesn't create the project or write its description. The
   description is kept in [MODRINTH.md](MODRINTH.md).
2. The `MODRINTH_TOKEN` secret (a Modrinth token with the **Create versions** scope) is set
   once for the whole WBMJunior-Minecraft organization, so this repo needs nothing added.

Without the token, releases still get built and attached to a GitHub release, and the
Modrinth step only does a dry run that lists what it would upload. To pause uploads, add
the Actions variable `MODRINTH_PUBLISH` with the value `false`.

## Each release

1. Set `version=` in `gradle.properties` and add a `## <version>` section to `CHANGELOG.md`.
2. Merge to `main`, then tag that commit and push the tag:

   ```
   git tag v1.0.0
   git push origin v1.0.0
   ```

The workflow then waits for the Build workflow on that commit to pass (it builds every
26.x line and runs the server self-test on both loaders, with and without Jade), takes its
8 jars, makes the GitHub release, and uploads each jar to Modrinth as its own version, for
example `1.0.0+26.4-fabric`. The 26.1 jar is listed for 26.1, 26.1.1 and 26.1.2, and the
26.4 jar for 26.4 and 26.4.1. Versions already on Modrinth are skipped, so a failed run can
be re-run.

Fabric versions list Fabric API as required. Jade and Mod Menu are optional and aren't
listed as dependencies, since the shared workflow only adds required ones.

A tag like `v1.1.0-beta.1` is published as beta on Modrinth and as a pre-release on GitHub.

## Adding a Minecraft version

Add `versions/<mc>.properties` (and a `common/src/compat/mc26_<minor>` folder if game names
moved), add the version to the matrix in `build.yml`, then raise `expected_jars` in
`release.yml` by 2.
