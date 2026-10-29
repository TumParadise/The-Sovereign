# The Sovereign — Beta v1.0

Android chess prototype using Kotlin, Gradle, and a custom Canvas view.

## Build APK on GitHub
1. Create/open the private repository `tamkingg/The-Sovereign`.
2. Upload the **contents** of this ZIP (not the ZIP file itself) to the repository root.
3. Commit to branch `main`.
4. Open **Actions** and run **The Sovereign Beta APK** if it did not start automatically.
5. Download artifact `The-Sovereign-v1.0-beta-APK`, then extract `app-debug.apk`.

## Current beta limitations
This is a visual and interaction prototype, not a complete chess implementation. It supports piece selection and basic pseudo-legal movement, captures, board flip, theme toggle, top-view toggle, new game, and automatic pawn-to-queen promotion. It does **not** yet enforce check/checkmate/stalemate, castling, en passant, repetition/50-move draw, insufficient material, or full undo/move history. Moves that expose a king to check are not blocked.

## Project boundary
This project is separate from NearCall. Do not upload these files to or overwrite the NearCall repository.


## Beta 1.1 changes
- Added launcher icon based on the supplied The Sovereign artwork.
- Translated visible interface labels and turn status into Thai.
- Added developer credit: Tum.
- Updated Android versionName to 1.1-beta (versionCode 2).

Note: This is a UI/source update; the chess rules remain a prototype and have not been fully validated.
