$ErrorActionPreference = "Stop"
Set-Location "$PSScriptRoot\backend"
python -m pip install -r requirements.txt
python run.py
