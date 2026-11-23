# Frontend manual integration checklist

Run the packaged application as described in the README, or start the test backend with `mvn spring-boot:test-run -Dspring-boot.run.main-class=com.matthung.ecospeak.BrowserTestApplication -Dspring-boot.run.arguments=--server.port=8081`. The test provider avoids paid dialogue generation; audio may require provider configuration. Open the corresponding local port.

- Open `/` and `/index.html`; verify the light blue and green theme, scenario input, allowance, and History navigation.
- With allowance available, submit a blank scenario, then a valid one. Check validation, loading, topic, phrase, ordered dialogue, retained input, and Generate Another. Generate again and verify replacement; simulate a failed request and confirm the previous result remains visible.
- Check daily and weekly allowance, exhaustion and reset information. Interrupt a generation response, reload, and use Recover pending result; confirm it recovers without an extra allowance. Verify allowance retry when the quota endpoint is unavailable.
- Open History, select a dialogue, and check direct access to `dialogue.html?id=<uuid>`, Go back, and Home. Check empty history, malformed IDs, expired records, and unavailable endpoints.
- On a generated dialogue, check audio preparation, disabled-until-ready Play, pause, resume, replay, speed options, retry, and the AI voice disclosure. On a saved dialogue, verify loading checks status without starting preparation. Confirm navigation and replacement stop old playback.
- Navigate using only the keyboard. Check visible focus, readable text and control boundaries, and status/error messages that do not rely on color. At 320 CSS pixels, check all three pages remain usable without horizontal page scrolling.
- Report the steps, expected and actual behavior, and any relevant screenshots for failures so they can be fixed and retested.
