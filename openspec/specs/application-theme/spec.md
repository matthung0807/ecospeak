# application-theme Specification

## Purpose

Give EcoSpeak a consistent, readable visual identity across its practice and history experiences.

## Requirements

### Requirement: Present a consistent color theme
The practice, history, and saved-dialogue pages SHALL use a consistent light blue and light green theme for prominent surfaces and accents.

#### Scenario: Navigate through the application
- **WHEN** a user visits the practice page, history list, and saved-dialogue page
- **THEN** each page visibly uses the light blue and light green theme with consistent presentation of navigation and controls

### Requirement: Keep themed content accessible
The theme SHALL maintain at least 4.5:1 contrast for normal text, 3:1 for large text and visible control boundaries, and a visible keyboard focus indicator. Status and error meaning SHALL NOT depend on color alone.

#### Scenario: Use controls and read status
- **WHEN** a user navigates with a keyboard or encounters a loading, error, or disabled state
- **THEN** focus and the state are distinguishable without relying on color alone
- **AND** displayed text and control boundaries meet the stated contrast ratios

### Requirement: Support narrow screens
The themed pages SHALL remain readable and usable at a viewport width of 320 CSS pixels without horizontal scrolling of the page.

#### Scenario: Open on a narrow screen
- **WHEN** a user opens each page at 320 CSS pixels wide
- **THEN** navigation, content, and controls remain visible and operable without page-level horizontal scrolling
