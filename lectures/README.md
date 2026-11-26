# Lecture PDFs

Put the INFO 4105 lecture PDFs in this folder (for example `1.pdf` … `6.pdf`,
`4105_week8.pdf`, `SEO_Friendly_Website_week9.pdf`).

- They are indexed automatically when the backend starts.
- After adding, changing or deleting a PDF, call `POST /api/reindex` (or restart the backend).
- File names like `3.pdf` or `4105_week10.pdf` are used to show the course week.

The PDFs are ignored by Git (see `.gitignore`) because they are course material,
so each team member copies them here locally.
