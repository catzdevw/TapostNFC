# TAPOST — NFC Business System

TAPOST connects physical NFC business cards and their matching QR codes to secure, editable digital profiles.

> **Status:** Greenfield planning / documentation. These diagrams describe the target system from the TAPOST PRD, not implemented features.

## Start here

**[View the complete TAPOST system flowchart](docs/SYSTEM_FLOW.md)**

The system has three interfaces on one platform:

- **Public website:** product information, order inquiries, published profiles, and the permanent NFC/QR card links.
- **Customer portal:** verified accounts, secure card activation, editable digital profile, publication settings, and linked cards.
- **Admin portal:** inventory, order review, manual payment verification, print/NFC provisioning, quality assurance, and fulfillment.

## Core rule

A physical card and its printed QR both point to the **same permanent TAPOST URL** (example: `https://<owned-domain>/t/<public-token>`). The URL identifies a card; it is **not** an account-claiming credential. Updating a published profile must never require rewriting the NFC tag.

## Engineering baseline

React + TypeScript + Vite frontend; Java + Spring Boot backend; PostgreSQL database; modular-monolith architecture.

The full product blueprint is *TAPOST Complete Product Requirements & System Build Blueprint v1.0* (23 November 2026). Its instruction to extend an old MVP is superseded: this repository starts fresh.
