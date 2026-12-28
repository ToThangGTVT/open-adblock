# core/designsystem

The only module that imports COUI (`io.github.suqi8.coui.kmp` 2.3.0). Features build screens from
the `App*` composables here and never use COUI or Material directly.

- `AppTheme` holds the brand palette and turns the app red while protection is off.
- `AppShell` hosts the floating tab bar and messages (`LocalAppMessages`); `AppNavDisplay` animates pages.
- `AppPage` is a page with a collapsing title. Put rows in its `PageList` and sheets beside the list,
  never inside a lazy item.
- `AppTabContent` slides between the tabs of `AppContentTabs`.
- `AppChoicePreference` picks from a menu; `AppChoiceSheet` is for long lists, with search.

Usage guidance goes behind an information icon (`AppHelpTooltip`). Status and errors stay visible.
