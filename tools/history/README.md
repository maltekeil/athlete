# Athlete history checker

Check one or more UTF-8 Athlete history v1 documents offline. Keep the schema next to the checker.
From this directory, with Python 3.10 or later and a user account, run the following commands.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python check_history.py history.json
```

On Windows use `py -m venv .venv` and `.venv\Scripts\python.exe`. Pass several filenames together to detect duplicate IDs across files. The checker reads the input without changing it. It reports the first syntax error per file and collects independent validation errors for parseable files.

`history.json:48:13 $.sessions[2].exercises[0].sets[1].reps` identifies line 48, column 13, third session, first exercise, second set. Missing fields point to the containing object. Lines and columns start at 1, array indices at 0.

Exit codes are 0 for no errors, 1 for invalid input and 2 for setup or file access failures. Warnings about local exercises do not fail validation. Built-in profiles reflect Athlete 0.22.0. Update the profile table when the app catalogue changes. The checker cannot verify local exercise definitions or conflicts with data already stored on a phone. It does not import data.

Run tests with `python3 -B -m unittest -v` in the same environment.
