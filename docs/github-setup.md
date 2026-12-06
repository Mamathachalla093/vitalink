# GitHub setup (Windows, SSH): one time only

## 1. Create an SSH key (PowerShell)
```powershell
ssh-keygen -t ed25519 -C "your-github-email@example.com"
# Press Enter to accept C:\Users\<you>\.ssh\id_ed25519 ; optionally set a passphrase
```

## 2. Load it into the ssh-agent, so you don't retype the passphrase (run PowerShell as Administrator once)
```powershell
Get-Service ssh-agent | Set-Service -StartupType Automatic
Start-Service ssh-agent
ssh-add $env:USERPROFILE\.ssh\id_ed25519
git config --global core.sshCommand "C:/Windows/System32/OpenSSH/ssh.exe"
```

## 3. Add the public key to GitHub
```powershell
Get-Content $env:USERPROFILE\.ssh\id_ed25519.pub | Set-Clipboard
```
GitHub → Settings → **SSH and GPG keys** → **New SSH key** → paste → Save.
Test it: `ssh -T git@github.com`. Type `yes` the first time. You should see "Hi <username>! You've successfully authenticated".

## 4. Create the repository on GitHub
github.com → **New repository** → name `vitalink` → **leave it empty** (no README, no .gitignore) → Create.

## 5. First push
```powershell
cd $env:USERPROFILE\IdeaProjects\vitalink
git config --global user.name  "Your Name"
git config --global user.email "your-github-email@example.com"
git init -b main
git add -A
git commit -m "VitalLink: connected care platform (Java 21, GraphQL, Kafka, RAG)"
git remote add origin git@github.com:<your-username>/vitalink.git
git push -u origin main
```

## Every update after that
```powershell
.\scripts\push.ps1 "what changed"
```
(If PowerShell blocks scripts: `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.)
