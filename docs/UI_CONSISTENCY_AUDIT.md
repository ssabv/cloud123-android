# UI Consistency Audit

Audit date: 2026-12-22

## Baseline and scope

Reviewed the Android UI source under app/src/main/java/com/cloud123/app/ui across the app shell, settings/account, files and transfer, media/player/preview, archive/trash/safe box/search/share, organizer, community, rename, and third-party site flows. The repository has no separate UI design-manual document. README.md describes the UI as Miuix style; the implemented baseline is ui/theme/Tokens.kt, ui/theme/Theme.kt, ui/components/PageScaffold.kt, and shared controls such as CloudSearch, FileListRow, and PreferenceComponents.

Severity means: P0 = app-blocking or critical accessibility/correctness; P1 = major primary-flow break or severe system-wide inconsistency; P2 = visible mismatch between related flows; P3 = local polish or tokenization. Findings are source-audit results; screenshot review is not implied.

## Findings and remediation

### P0

- None found in the source audit.

### P1

- None found in the source audit.

### P2

- **Edge-to-edge bottom safety:** personal account, password, phone-change, and device-list content did not consistently reserve navigation-bar insets. Added dynamic bottom inset handling at those scroll/content viewports. Kept the home tabs' existing dock/system bottomClearance model unchanged to avoid double spacing.
- **Account form actions:** password settings used the 56dp login-control height and title-sized text while phone change used the shared 44dp action size and body text. Aligned the password settings action to the standard 44dp button and 48dp read-only field.
- **Multi-select header:** share-list selection used a body row rather than the shared file/search/trash/safe-box SelectionTopBar. Reused the shared header.
- **File-list rows:** trash entries used nested cards and search results omitted the divider used by file and safe-box lists. Reused FileListRow for trash and added the matching inset divider to search.
- **Folder-picker family:** the cloud organizer picker remains a full page because it has server refresh/pagination and a persistent current-directory selection; the local filesystem picker remains a dismissible sheet. Unified folder icon treatment, centered empty/loading/error state placement, and primary CTA while preserving those distinct navigation and loading semantics.

### P3

- **Preview controls/states:** PDF preview used a fixed top inset and lacked download/retry; image/audio overlay controls were 36dp hit targets. Switched PDF to the dynamic status-bar inset, added download/retry, aligned loading presentation, and standardized hit targets to 44dp while retaining 36dp visible circles.
- **File/folder iconography:** standardized archive-folder and shared-link item icons with the shared file/folder icon components; safe-box loading now uses the same centered progress indicator as adjacent list pages.
- **Search controls:** community and third-party movie searches duplicated TextField/button composition. Reused CloudSearch with an optional explicit search action and configurable horizontal inset.
- **Typography and dividers:** added semantic FontSize.micro (11sp), FontSize.footnote (13sp), and FontSize.titleCompact (17sp) tokens, migrated repeated usages, and replaced remaining UI-local 0.5dp divider/border literals with Control.hairline.
- **Toolbar spacing:** removed extra 24dp spacers between the favorites toolbar actions to match adjacent page toolbars.

## Validation

- Source review and git diff --check with CRLF-aware whitespace handling; no local Android build was run.
- GitHub Actions run 50891977784 on beta commit 7a09032 passed unit tests, release APK build, and artifact upload. Release-note generation and publishing were skipped.
- Screenshot-based visual validation is pending: this session exposes no Android emulator or screenshot-sandbox interface. The CI build validates compilation/tests and provides an APK artifact, but does not produce UI screenshots.
