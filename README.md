
# ABHAYAM: Smart Crime Tracker & Emergency Portal

A multi-role web platform where citizens report incidents, police and courts track them, and admins manage users. A local LLM (via Spring AI + Ollama) analyses each report and assigns a threat level, with a rule-based fallback if the AI is unavailable.

**Stack:** Java 17, Spring Boot 3.3, Spring AI (Ollama), Spring Data JPA, Thymeleaf, Bootstrap 5, MySQL.

## Features

- **Role-based dashboards:** Citizen, Police, Court and Admin, plus a public accountability feed
- **One-tap SOS alert:** creates a HIGH-priority incident immediately
- **Anonymous filing:** reporter identity is hidden behind a masked ID (`ANON-CASE-<id>`)
- **AI threat analysis:** each incident gets a threat level (LOW / MEDIUM / HIGH) and a short safety summary from a local LLM (`llama3.2`). If the model is down, a keyword-based rule engine takes over
- **Evidence attachments:** images, video or audio can be attached to a report and previewed by authorized roles
- **Case workflow:** `PENDING` → `UNDER_INVESTIGATION` → `RESOLVED`, with live counts on the dashboards
- **Public feed of high-alert cases** with masked identities (only token, category, area, police action, court stage and status are shown)
- **Admin user inspector:** view a user's profile and their incident trail
- **Secure accounts:** BCrypt password hashing; police, court and admin sign-ups require a secret registration key

## Screenshots

<!-- Add 2-3 screenshots to a docs/ folder and link them here, for example: -->
<!-- ![Citizen dashboard](docs/citizen-dashboard.png) -->

## Tech stack

| Layer | Tools |
|---|---|
| Backend | Java 17, Spring Boot 3.3.1, Spring MVC, Spring Data JPA, Bean Validation |
| AI | Spring AI 1.0.0-M1, Ollama (`llama3.2`) |
| Security | Spring Security Crypto (BCrypt), role keys for privileged sign-ups |
| Frontend | Thymeleaf, HTML5, CSS3, Bootstrap 5 |
| Database | MySQL |
| Build | Maven (`mvnw` wrapper included) |

## Getting started

### Prerequisites
- Java 17
- MySQL running on `localhost:3306`
- [Ollama](https://ollama.com) installed, with the model pulled:
  ```bash
  ollama pull llama3.2
