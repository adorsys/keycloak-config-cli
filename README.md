## Getting Started

Make sure to have python installed.

On ubuntu

```bash
sudo apt install python3.8
```
On macos

```Bash
brew install python@3.8
```

Create the virtual environment in the root directory of your project.
```Bash
python3 -m venv venv
```

Activate the virtual environment
```Bash
source venv/bin/activate
```

install the requirements needed

```bash
pip install mkdocs-material
pip install "mkdocs-material[imaging]"
```

Start the documentation.

```Bash
mkdocs serve
```

The page with the test results per Keycloak version shows `data/ci-evidence.json`.
To update this file with the last CI run of `main`, set `GITHUB_TOKEN` to a token
that can read public repositories and run:

```Bash
python scripts/ci_evidence.py
```
