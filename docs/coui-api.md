# COUI

The app uses COUI 2.3.0 (ColorOS 17 design) from Maven Central: `coui-ui`, `coui-preference`,
`coui-icons`, `coui-blur` and `coui-navigation3-ui`. All five are pinned in the version catalog, and
only `core/designsystem` depends on them.

Read these at tag `v2.3.0` before using a new component:

- `.claude/skills/coui-app/` — page scaffold, component map and pitfalls
- `docs/guide/upgrading.md` — changes between versions
- the component's source, for its exact parameters

Notes:

- `coui-navigation3-ui` supplies `androidx.navigation3.ui.NavDisplay`. Do not add Jetpack's
  `navigation3-ui` as well.
- `coui-blur` needs minSdk 33. Without runtime shaders the bars and sheets are opaque.
- COUI's Home icon is filled only, so the tab icons that need an outline and a filled form are in
  `AppIcons.kt`.
