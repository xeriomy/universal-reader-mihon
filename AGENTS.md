# Repository rules for this fork

This is a fork of Tsundoku / Mihon, based on Apache-2.0 licensed code. These rules apply to all agents and contributors working here.

## Build system

- Do **not** edit the `gradle/` included build (`gradle/build-logic/**`, version catalogs, or any file under `gradle/`). It is shared build infrastructure: change it only in a dedicated, separately reviewed task.
- Do not edit files outside your assigned ownership boundary. When a phase splits files between agents, respect those boundaries even if a fix looks tempting.

## Licensing

- No unlicensed code copying. This project is Apache-2.0; any vendored or copied code must carry a compatible license and attribution. Do not paste in code from incompatible or unknown sources.

## Verification

- CI is the proof. A change is not "done" because it compiles locally or looks correct: the green CI run is the evidence. Do not claim a CI run that did not happen, and do not leave CI red on known pre-existing failures — report them instead.
- Static-validate YAML and shell scripts when CI cannot be run. Report the exact diff instead of asserting untested behavior.

## Compatibility claims

- No fake compatibility. Only document formats and features that are actually implemented, and state the limitations (for example, encrypted archives, rendered page images without text selection, synthesized speech rather than audio-file playback, and features that are explicitly not implemented).

## Upstream

- Keep the `upstream` remote for merges from `tsundoku-otaku/tsundoku`; do not remove or repoint it. Merge from upstream rather than duplicating its changes by hand, and keep fork-specific changes isolated so merges stay clean.
