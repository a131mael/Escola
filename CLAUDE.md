# Regras deste repositório

## Git é obrigatório a cada sessão de trabalho, sem exceção

Depois de qualquer edição neste repo (ou no EscolaBeans), antes de considerar a tarefa terminada:

1. `git checkout -b <nome-da-branch>`
2. Commitar as mudanças (pode ser mais de um commit, agrupado por assunto)
3. `git checkout master && git merge <branch> --no-edit`
4. `git push origin master`
5. Apagar a branch local

Nunca deixar mudanças só na working directory entre uma tarefa e outra. Isso já aconteceu
várias vezes e o usuário já cobrou isso repetidamente — não é opcional, é o último passo de
toda tarefa neste repo, mesmo que pareça pequena ou que o deploy já tenha sido feito direto
no servidor.
