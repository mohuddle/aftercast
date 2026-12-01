# :app

The main application module that integrates all features and hosts app-specific UI screens not large enough for their own module.
`PodcastApp` initializes the app; `ClientConfigurator` registers service implementations (download, sync) at startup.

The collapsed player is the round Now Playing button in `split_chrome`. `ExternalPlayerFragment` still loads the current episode and calls `setPlayerVisible()`. The full player remains the bottom sheet, with peek height 0.
