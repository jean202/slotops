# SlotOps

SlotOps is a space and resource reservation operations SaaS for small offline businesses.

## What It Solves

- Operators manage locations, reservable resources, schedules, blackout dates, and reservation rules.
- Customers reserve rooms, courts, studios, or equipment by date and time.
- Staff handle approvals, cancellations, usage status, and notifications from one admin console.

## Target Customers

- Study room operators
- Practice room operators
- Photo studio operators
- Sports court operators
- Meeting room and equipment rental teams

## Core Product Principles

- Resource reservation, not ticket sales
- Time-slot operations, not seat-based booking
- Operator workflow first
- Rebuilt from scratch with domain terms unrelated to event ticketing

## Running Locally

The API needs a JWT signing secret of at least 32 bytes; there is no default, so it will not start without one.

```bash
cd slotops-api
JWT_SECRET="$(openssl rand -base64 48)" ./gradlew bootRun
```

Tests use their own secret in `src/test/resources/application.yml`.

## Documents

- [01 Product Spec](docs/01-product-spec.md)
- [02 ERD Draft](docs/02-erd-draft.md)
- [03 REST API Draft](docs/03-rest-api-draft.md)
- [04 Spring Boot Structure](docs/04-spring-boot-structure.md)
