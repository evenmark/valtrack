# Valtrack

Valtrack is a modern, lightweight, and native Android application designed to track running transactions, debt, or expenses in real-time by automatically listening to and parsing banking, wallet, and credit card notifications.

---

## How It Works
Valtrack uses a background `NotificationListenerService` to observe notifications posted by specific target apps. When an alert arrives, the app automatically runs a hybrid parsing routine (combining custom keywords, currency symbols, and optional regex rules) to extract transaction amounts, dynamically updating your running total.

---

## Core Features

### 1. Auto-Notification Listening
* Runs a background service that observes alerts from selected targets (such as Google Wallet, Apple Pay, banking, or credit card apps).
* Processes notification titles and body texts instantly.

### 2. Hybrid Parsing Engine
* **Keywords**: Link specific keyword patterns (e.g. *Charged*, *Paid*, *Spent*) to trigger adjustments.
* **Custom Regex Rules**: Write custom regular expressions for specialized notification body structures.
* **Custom Currency Symbols**: Support for multiple currencies (`$`, `£`, `€`, `kr`, etc.).

### 3. Material 3 Dynamic Theme
* Integrates directly with Android's Monet Engine (Android 12+), automatically styling the dashboard, layouts, and cards to match your active wallpaper palette.

### 4. Custom Home Screen Widget ("Tracked Value")
* Display your running totals right on your home screen in bold, modern typography.
* **Google Sans Flex Support**: Uses system Google Sans Flex variable font configured with a rounded corner theme.
* **Live Layout Previews**: Interactive preview inside the widget picker renders dynamically matching your theme.
* **Auto Scroll-to-Card**: Tapping the widget launches the app and automatically scrolls the selected card into focus.

### 5. Developer Notification Simulator (Easter Egg)
* Obscured testing features. Tap the **"Valtrack"** header on the dashboard **5 times in rapid succession** to open the developer dialog and post simulated alerts.

---

## Tech Stack
* **Language**: 100% Kotlin
* **UI Framework**: Jetpack Compose (Material 3)
* **Storage**: Gson serialization stored in `SharedPreferences`
* **Widget System**: Android RemoteViews
* **Build System**: Gradle Kotlin DSL

---

## Project Structure
* **`MainActivity.kt`**: Entry point, compose navigation, and screens.
* **`model/`**: Kotlin models representing cards and logs.
* **`repository/`**: persistence layer mapping Gson serialization.
* **`service/`**: notification interceptor service.
* **`widget/`**: widget providers and config screens.
* **`res/`**: vector assets, widget layouts, and color schemas.

---

## Installation & Setup
1. Clone this repository: `git clone https://github.com/evenmark/valtrack.git`
2. Open the project in Android Studio.
3. Build and deploy to a device running Android 12+ (API 31+).
4. **Important**: Grant notification listener access under *Settings > Apps > Special App Access > Notification Access*.
