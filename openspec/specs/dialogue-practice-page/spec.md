# Dialogue Practice Page

## Purpose

Describe the existing single-page interface for generating and reading English practice dialogues.

## Requirements

### Requirement: Open the practice page
The system SHALL forward requests for `/` to `/index.html`. After confirming an authenticated registered session, the page SHALL display the EcoSpeak heading, `Practice natural English in 3 minutes.` subtitle, a labeled editable scenario input with an example such as `Ordering coffee`, and a `Generate Dialogue` button. Loading, error, and result sections SHALL initially be hidden. The page SHALL provide no target phrase input control.

#### Scenario: Initial page
- **WHEN** an authenticated registered user opens `/`
- **THEN** the practice page displays its heading, subtitle, empty scenario input, example, and generation button
- **AND** no generated dialogue, loading indicator, or error is initially visible

### Requirement: Show generation progress
For a valid scenario, the page SHALL send `POST /api/dialogs/generate` with `Content-Type: application/json` and a JSON `scenario` containing the current input with surrounding whitespace removed. While pending, it SHALL disable the generation button, show `Generating...`, and hide previous errors. It SHALL leave an already visible result displayed while waiting.

#### Scenario: Generate another dialogue
- **GIVEN** a previously generated result is visible and the scenario input is valid
- **WHEN** the user starts another generation
- **THEN** the button is disabled and the loading indicator is visible
- **AND** the previous result remains visible while the request is pending
- **AND** the request contains the trimmed scenario value captured when generation starts

### Requirement: Display generated content
After a successful HTTP response, JSON processing, and complete response validation, the page SHALL display the topic, a section labeled `Target Phrase`, and ordered dialogue entries with the speaker followed by a colon and the entry text. It SHALL replace the previous dialogue entries, reveal the result section, and change the button label to `Generate Another`. Topic, target phrase, speaker, and dialogue text SHALL be inserted using `textContent`.

#### Scenario: Display a successful result
- **WHEN** a request returns a successful, valid dialogue response
- **THEN** the page shows its topic, target phrase, and dialogue entries in response order
- **AND** a subsequent successful generation replaces the displayed content
- **AND** generated text is rendered as text rather than interpreted as HTML

### Requirement: Report failures and allow another attempt
The page SHALL treat non-success HTTP status codes and invalid dialogue responses as failures and SHALL catch fetch, JSON parsing, and rendering exceptions. On failure it SHALL log the exception and show `Something went wrong. Please try again.`. After success or failure it SHALL hide the loading indicator and enable the button. Response validation SHALL precede all result updates so validation failures preserve the previous result.

#### Scenario: Request fails before rendering
- **GIVEN** an earlier result is visible
- **WHEN** the next fetch fails or returns a non-success HTTP status
- **THEN** the generic error is shown and the earlier result remains visible
- **AND** the loading indicator is hidden and the user can click the button again

#### Scenario: Response processing fails
- **WHEN** JSON parsing or rendering throws an exception
- **THEN** the page shows the generic error and enables another attempt
- **AND** a JSON parsing failure leaves any previous result unchanged
- **AND** unexpected rendering exceptions remain caught without requiring rollback of valid-response rendering

#### Scenario: Invalid response preserves previous success
- **GIVEN** a valid result is visible
- **WHEN** a subsequent response fails validation
- **THEN** the existing topic, target phrase, every dialogue entry, result visibility, and generation button label remain unchanged
- **AND** the generic error is shown, loading stops, the button is enabled, and the scenario input is retained

#### Scenario: Invalid first response
- **GIVEN** no successful result has been displayed
- **WHEN** the response fails validation
- **THEN** the result remains hidden and the button retains its initial label
- **AND** the generic error is shown, loading stops, and another attempt is available

#### Scenario: Retry succeeds after invalid response
- **GIVEN** a response failed validation
- **WHEN** the user retries with a valid scenario and receives a valid response
- **THEN** the previous error is hidden and the new complete result is displayed
- **AND** loading stops and the generation button is enabled

### Requirement: Reject blank scenario input
The page SHALL reject empty or whitespace-only scenario input before sending a generation request and SHALL show `Please enter a scenario.`. Invalid submission SHALL leave the input editable and any previous result visible, without showing a pending generation state.

#### Scenario: Empty input
- **WHEN** a user attempts to generate with an empty scenario
- **THEN** the page shows `Please enter a scenario.` and sends no backend request
- **AND** the input remains editable and no loading indicator is shown

#### Scenario: Whitespace-only input
- **GIVEN** a previous result is visible
- **WHEN** a user attempts to generate with only spaces or other whitespace
- **THEN** the same validation message is shown and no backend request is sent
- **AND** the previous result remains visible

### Requirement: Edit the scenario and generate again
The page SHALL retain the scenario after successful or failed generation and allow editing it before the next attempt. A subsequent generation SHALL use the current scenario and display a successful response through the existing topic, target phrase, and dialogue interface, replacing the previous result.

#### Scenario: Generate for a revised scenario
- **GIVEN** a dialogue for `Ordering coffee` is displayed
- **WHEN** the user changes the scenario to `Making an appointment` and generates again successfully
- **THEN** the new request contains `Making an appointment`
- **AND** the returned topic, target phrase, and dialogue replace the previous content
- **AND** the revised scenario remains in the input

#### Scenario: Retry after failure
- **GIVEN** generation failed and the existing generic failure message is shown
- **WHEN** the user edits the retained scenario and submits valid input
- **THEN** the page hides the previous error, sends the revised scenario, and allows another attempt after the request completes

### Requirement: Validate complete dialogue responses before display
Before changing displayed results, the page SHALL require a response object with nonblank string `topic` and `targetPhrase` fields and a nonempty `dialogue` array. Every entry SHALL be an object with nonblank string `speaker` and `text` fields. Missing, null, wrongly typed, empty, or whitespace-only required values SHALL cause failure. Additional fields SHALL be allowed.

#### Scenario: Invalid top-level response or fields
- **WHEN** a successful HTTP response contains JSON that is null, a primitive, an array, or an object with missing, null, wrongly typed, empty, or whitespace-only topic or targetPhrase
- **THEN** the page rejects it before changing any displayed result content
- **AND** it uses the existing failure message and allows retry

#### Scenario: Invalid dialogue collection
- **WHEN** a response has otherwise valid fields but dialogue is missing, null, not an array, or an empty array
- **THEN** the page rejects it without changing any previous result

#### Scenario: Invalid entry after a valid entry
- **GIVEN** a response has valid topic and targetPhrase and its first dialogue entry is valid
- **WHEN** a later entry is null, not an object, or has missing, null, wrongly typed, empty, or whitespace-only speaker or text
- **THEN** the entire response is rejected before any result content is changed

#### Scenario: Complete response with additional fields
- **WHEN** a response meets all required field checks and contains additional fields
- **THEN** it is accepted for display without requiring a specific speaker name, dialogue length beyond nonempty, or target phrase occurrence

### Requirement: Open history from the practice page
The practice page SHALL provide a `History` button navigating to `history.html`. Generation SHALL continue to display content on `index.html` without automatic navigation to a saved-dialogue page.

#### Scenario: Open history
- **WHEN** the user selects `History` on the practice page
- **THEN** the browser opens `history.html`

#### Scenario: Generate without leaving home
- **WHEN** a valid generated response arrives
- **THEN** the existing topic, phrase, and dialogue display updates on `index.html` without navigation

### Requirement: Warn when generated content could not be saved
For a valid generation response with `historySaved: false`, the practice page SHALL display `Dialogue generated, but could not be saved to history.` alongside the complete result. This warning SHALL NOT be treated as generation failure or prevent another generation. The warning SHALL initially be hidden and cleared when a subsequent valid generation starts. Existing invalid-response and generation-error handling SHALL remain intact.

#### Scenario: Save failure still displays result
- **WHEN** a valid response reports `historySaved: false`
- **THEN** the complete new dialogue replaces the old result and the save warning appears
- **AND** loading ends, the button is enabled and labeled `Generate Another`, and the scenario is retained

#### Scenario: Successful save after warning
- **GIVEN** a save warning is visible
- **WHEN** the user starts another valid generation and receives `historySaved: true`
- **THEN** the warning is cleared and the new dialogue is displayed normally

#### Scenario: Invalid content remains a generation failure
- **WHEN** a response fails the existing complete-dialogue validation
- **THEN** the existing generic error and preservation of any previous result apply rather than showing a save warning as success

### Requirement: Play the displayed saved dialogue
The practice page SHALL show a keyboard-accessible Play button above complete dialogue lines and disclose `AI-generated voices`. Playback SHALL use the displayed result's valid `historyId` only when `historySaved` is true. Unsaved results SHALL keep text visible and show a disabled Play control with an explanation that audio requires saved history.

#### Scenario: Saved result
- **WHEN** a valid result with a saved UUID is displayed
- **THEN** the page displays the text immediately, shows disabled grayed-out Play above the lines, and automatically requests audio preparation for that UUID

#### Scenario: Unsaved or missing UUID
- **WHEN** valid dialogue text arrives with failed saving or without a usable saved UUID
- **THEN** the dialogue remains readable and Play is disabled with an explanation
- **AND** existing save warnings and generation behavior remain intact

### Requirement: Show audio preparation and playback states
Pending preparation SHALL show `Generating audio…` and disabled Play. Readiness SHALL enable Play without autoplay. Play SHALL only play existing audio with Pause, resume, and replay. Preparation failure SHALL keep Play disabled and offer separate Retry audio for the saved UUID. Audio errors SHALL have separate actionable messages without changing dialogue text or generation controls.

#### Scenario: First playback and replay
- **WHEN** preparation completes successfully
- **THEN** Play becomes enabled without autoplay; selecting it plays existing audio and offers Pause while playing
- **AND** subsequent replay uses ready audio without another paid generation

#### Scenario: Playback permission or audio failure
- **WHEN** audio preparation or playback fails
- **THEN** the page shows an audio-specific message and keeps Play disabled after preparation failure and offers separate Retry audio, or offers a playback retry for a playback-only failure
- **AND** complete dialogue text remains visible

#### Scenario: Saved record expires
- **WHEN** preparation or status reports that the displayed UUID is no longer retained
- **THEN** the page explains that audio is unavailable because history expired and stops polling
- **AND** the displayed dialogue text remains readable

### Requirement: Keep playback associated with the displayed result
A successful replacement dialogue SHALL stop old playback, clear old audio state, and ignore late preparation and playback completions for the previous UUID. While another text generation is pending or fails validation, retained result playback SHALL remain associated with the retained UUID. Leaving the page SHALL stop playback and polling.

#### Scenario: Replace while audio is pending
- **WHEN** a new valid dialogue replaces an earlier one while its audio is being prepared
- **THEN** the previous completion cannot start playback or update the new result's controls

#### Scenario: Text generation fails
- **WHEN** a subsequent text generation fails or returns invalid content
- **THEN** the previous valid result and its UUID association remain intact

### Requirement: Gate all learning pages on authentication
Practice, history, and saved-dialogue pages SHALL resolve authentication before fetching learning data or showing learning controls. Anonymous visitors SHALL see a clear Google sign-in invitation; disabled authentication SHALL show an unavailable indication. Failed authentication checks SHALL show a retryable error while learning remains locked. The shell SHALL preserve theme controls, keyboard accessibility, and usability at 320 CSS pixels.

#### Scenario: Anonymous entry and deep link
- **WHEN** an anonymous user opens index.html, history.html, or dialogue.html?id=<uuid>
- **THEN** the sign-in shell appears without learning requests, dialogue content, quota, or active audio controls

#### Scenario: Successful sign-in
- **WHEN** Google sign-in completes and the persisted account is confirmed
- **THEN** learning controls become available and all loaded content and allowance belong to that account

#### Scenario: Authentication unavailable
- **WHEN** authentication is disabled or its status cannot be loaded
- **THEN** learning remains locked with an unavailable indication or retryable status error respectively

### Requirement: Clear account-specific client state on session changes
Logout, observed session expiry, or an account change SHALL clear prior dialogue, history, quota, pending retry state, and audio URLs; stop playback and polling; and ignore stale responses. Client pending-generation state SHALL be namespaced by internal account ID. Pages SHALL recheck identity on foreground return and coordinate logout/account changes across tabs. HTTP 401 from a learning API SHALL restore the locked sign-in shell.

#### Scenario: Account switch with pending generation
- **WHEN** A signs out and B signs in while A's generation or audio work is pending
- **THEN** B sees only B's content and allowance, with no recovery action or late response from A

#### Scenario: Another tab signs out
- **WHEN** logout is observed from another same-origin tab
- **THEN** displayed learning content is cleared and playback/polling stop in the current tab

#### Scenario: Session expires
- **WHEN** a learning request returns HTTP 401 or a foreground identity check finds the session expired
- **THEN** the page clears account-specific content and offers sign-in without automatically retrying generation

### Requirement: Present the current account's generation allowance
After authentication, the practice page SHALL load its owner's quota on entry, after generation outcomes, on foreground return, and at next availability. It SHALL show daily and weekly used/limit counts and reservations, disable new generation while quota is unknown or exhausted, and show reset timing in the configured timezone. Recovering that account's pending result SHALL remain possible when new generation is quota-blocked.

#### Scenario: Available or exhausted allowance
- **WHEN** the account's current quota is loaded
- **THEN** displayed counts and generation availability reflect only that account's allowance and any blocking reset

#### Scenario: Lost response recovery
- **WHEN** an authenticated account retries an unresolved logical generation after reload
- **THEN** its same key and normalized scenario are reused without new successful usage for a completed retry

#### Scenario: Quota unavailable
- **WHEN** quota retrieval fails
- **THEN** new generation stays disabled with an allowance retry control while authenticated history and playback remain available

### Requirement: Send CSRF tokens for authenticated mutations
The frontend SHALL obtain and send a valid CSRF token on generation and audio-preparation POST requests as well as sign-out. Sign-in or session changes SHALL invalidate cached token assumptions. A rejected mutation SHALL NOT trigger an automatic new generation with a different idempotency key.

#### Scenario: Authenticated mutation
- **WHEN** a signed-in user starts generation or audio preparation
- **THEN** the request carries the current CSRF token and uses only the current account's state

## Implementation References

- `src/main/java/com/matthung/ecospeak/controller/HomeController.java`
- `src/main/resources/static/index.html`
