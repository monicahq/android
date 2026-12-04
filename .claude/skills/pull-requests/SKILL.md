---
name: pull-requests
description: Conventions for writing clear, human-friendly pull requests, including Conventional Commits titles, descriptions, accessibility notes, and screenshots. Use when the user wants to create or open a pull request, or write a PR title or description. Trigger whenever a pull request, PR, or merge request is mentioned.
---

# Create a pull request

A pull request should be easy to understand at a glance, even for someone who has never read the codebase.

Write like a human explaining what changed to another human.

Clarity over brevity. Outcomes over implementation. Plain English over technical jargon.

Commit messages, branches, types and scopes are in the `commits` skill. Its rule never to mention Claude, an AI or an assistant applies to every pull request.

## Title

- The title MUST follow the Conventional Commits format: `type(scope): sentence`, with a type and a scope from the `commits` skill.
- Use simple, natural English.
- Describe what the change does, not how it is implemented.
- Use the shortest title that accurately describes the change.
- Aim for fewer than 70 characters, including the prefix.
- Prefer a single clear idea over a list of changes.
- Start the sentence with a simple action verb.
- Avoid uppercase except for proper nouns and acronyms.
- Avoid unnecessary technical vocabulary and robotic phrasing.
- Avoid words such as "implement", "introduce", "enhance", "leverage", "utilize", and "capabilities" when a simpler word works.
- If the title sounds unnatural in everyday English, rewrite it.
- Avoid vague titles such as "improve contact management" when a more specific title is possible.

### Title examples

Bad:
- `feat(contacts): implement contact list pagination capabilities`
- `fix(auth): resolve token invalidation on instance change`
- `feat(contacts): draw each field of a contact's template pages by type`
- `feat(ui): introduce dark theme support`
- `fix(data): address stale cache invalidation after sync`

Good:
- `feat(contacts): load more contacts while scrolling`
- `fix(auth): stay signed in after changing instance`
- `feat(contacts): show every field on a contact's pages`
- `feat(ui): add a dark theme`
- `fix(data): show the latest changes after a sync`

## Description

The description explains what this PR brings to the people using the app, or to developers, depending on who is affected by the change.

- The description MUST contain only bullet points, optional short headings, and images.
- Every line containing content MUST be a bullet, a short heading, or an image.
- Never write introductory or closing paragraphs.
- Explain what changes concretely for the people affected.
- Prefer outcomes over implementation details.
- Explain what people can now do, what works better, or what has been fixed.
- For bug fixes, describe the problem that no longer happens.
- For internal changes, explain what becomes simpler, safer, faster, or easier to maintain, when supported by the actual changes.
- Use everyday English and short, natural sentences.
- Use one idea per bullet.
- Keep each bullet concise without sacrificing clarity.
- Aim for 3 to 6 bullets for a typical PR.
- Smaller PRs may need only one bullet.
- Do not add filler to reach a minimum number of bullets.
- Put the most important changes first.
- Do not repeat the title.
- Do not list files, classes, functions, composables, or internal implementation details unless they are essential to understanding the change.
- Do not list routine test additions or documentation updates unless they are useful to the reader.
- Explain new concepts in simple terms when necessary.
- Preserve important limitations, compatibility considerations (such as the Monica server version a change needs), and changes in behavior.
- Only use headings when several distinct areas genuinely need grouping.
- Headings MUST be two or three words.
- Never make unsupported claims about performance, security, usability, compatibility, or reliability.
- Avoid marketing language, exaggeration, and generic AI phrasing.

### Description examples

Bad:

- Implement an intent dispatch for the phone, email and URL field types.
- Serialize layout fields with `stores_value` set to false.
- Cache downloaded file content in the application cache directory.

Good:

- Tap a phone number to call it.
- Contact pages show their headings, help texts and dividers.
- Opened files are erased with the offline copy.

Bad:

- Implement validation logic for duplicate email addresses.
- Enhance error handling in the contact creation form.

Good:

- Prevent contacts from being created with duplicate email addresses.
- Show a clear error when a contact cannot be created.

Bad:

- Introduce a configurable notification delivery scheduling mechanism.
- Persist notification preferences in local storage.

Good:

- Choose when to receive notifications.
- Remember notification preferences after the app restarts.

### Writing style

Prefer simple words and expressions:

| Avoid | Prefer |
| --- | --- |
| Implement | Add |
| Introduce | Add |
| Enable the ability to | Allow |
| Utilize | Use |
| Enhance | Improve |
| Leverage | Use |
| Resolve an issue where | Fix |
| Persist preferences | Remember preferences |
| Render | Show |
| Navigate to | Open |
| Propagate changes | Update |
| Provide support for | Support |

Technical vocabulary is acceptable when necessary, particularly for the build, security, the API the app reads, and internal changes. Do not simplify technical information to the point of making it inaccurate.

## General requirements

- You MUST indicate the issue the PR closes, if applicable, using a bullet such as `- Closes #12`.
- Do not mention issues otherwise. A server pull request the change depends on is a compatibility consideration, and it is named.
- Push only when the user asks for it, with `git push --set-upstream origin <branch>`, so the local branch tracks the remote one.

## Accessibility

- A change visible on screen says, in a bullet, which accessibility checks were done (TalkBack, largest font, dark theme), following `docs/accessibility.md`.
- Say which checks are still to do. Never claim a check that was not done.

## Screenshots

- Screenshots are not required.
- When one is added on request, take it with the `take-screenshot` skill and attach it with `gh pr create --attach '/tmp/name.png#alt text'`. Screenshots are never committed.
- The alt text MUST say what the image shows.
- An image is a line of its own. Do not introduce it with a sentence.

## Final review

Before creating the PR, review the title and description.

Ask yourself:

- Would someone unfamiliar with the code understand the change?
- Is it clear what this PR actually brings?
- Does it sound like something a human would naturally write?
- Is the title specific enough to be useful?
- Can any word be replaced with a simpler one?
- Is every claim supported by the actual changes?
- Are important limitations and compatibility considerations preserved?
- Is the correct scope used?
- Are the accessibility checks stated, when the change is visible on screen?
- Is the issue being closed referenced, if applicable?
- Is there no mention of Claude, an AI or an assistant?

If any answer is unsatisfactory, rewrite the title or description, or complete the missing requirements before creating the PR.
