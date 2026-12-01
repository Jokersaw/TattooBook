# TattooBook — ЛР №8: Docker и Jenkins

Скопировать содержимое этого архива в корень **текущего исправленного проекта** (рядом с pom.xml). Исходники Java архив не заменяет. В проекте уже есть .gitignore, исключающий .env, target, media и .idea. Не добавлять файлы с реальными паролями и пользовательскими данными в Git.

## Windows CMD

```cmd
cd /d C:\Users\User\TattooBook
copy .env.example .env
notepad .env
```

Задать два разных локальных тестовых пароля вместо CHANGE_ME_DB и CHANGE_ME_ADMIN (не менее 8 символов для администратора; для простоты без пробелов и специальных символов CMD). Не публиковать .env. Отдельная БД CI не использует существующий контейнер tattoobook-db. Приложение CI: 8081, Jenkins: 8090; локальный запуск IDEA может оставаться на 8080.

## Jenkins

```cmd
docker build -t tattoobook-jenkins -f ci/Dockerfile.jenkins ci
docker run -d --name tattoobook-jenkins -p 127.0.0.1:8090:8080 -v tattoobook_jenkins_home:/var/jenkins_home -v /var/run/docker.sock:/var/run/docker.sock --env-file .env tattoobook-jenkins
docker exec tattoobook-jenkins cat /var/jenkins_home/secrets/initialAdminPassword
```

Если последний файл ещё не существует, посмотреть `docker logs tattoobook-jenkins` и повторить после появления сообщения об инициализации. Открыть http://localhost:8090, ввести первоначальный пароль, установить suggested plugins, создать своего пользователя. Этот локальный Jenkins работает от root и получает доступ к Docker daemon: он предназначен только для доверенного учебного кода; не публиковать порт и не подключать чужие репозитории. Изменение .env после создания контейнера не меняет его переменные: для смены паролей контейнер потребуется пересоздать, не удаляя volume Jenkins. Пароль уже инициализированной БД также не меняется автоматически.

## GitHub

Создать пустой репозиторий TattooBook (публичный только при согласии, иначе приватный с Jenkins Git credentials). Из CMD в корне проекта:

```cmd
git init
git add .
git status --short
git commit -m "Implement TattooBook and Docker Jenkins pipeline"
git branch -M main
git remote add origin https://github.com/YOUR_LOGIN/TattooBook.git
git push -u origin main
```

Если Git требует имя/email, задать `git config user.name "Your Name"` и `git config user.email "your-email"` (можно GitHub noreply). Проверить перед коммитом, что .env не попал в staged. Если origin уже есть, проверить `git remote -v` вместо повторного добавления. Для приватного репозитория в Jenkins добавить Git credentials (username + GitHub token с правом чтения репозитория), не вставлять токен в URL.

## Pipeline

Jenkins → New Item → TattooBook → Pipeline → OK. В Pipeline Definition выбрать Pipeline script from SCM, SCM Git, Repository URL — URL собственного репозитория, Branch Specifier `*/main`, Script Path `Jenkinsfile`. Save → Build Now. Pipeline: Checkout → Build and Test (Maven verify) → Docker Image → Deploy (Compose) → Health Check. После первой сборки Jenkins также периодически проверяет изменения SCM.

Проверка из CMD:

```cmd
docker compose -p tattoobook-ci ps
curl http://localhost:8081/actuator/health
```

Ожидается `{"status":"UP"}`. UI: http://localhost:8081. База CI пустая при первом запуске, администратор создаётся с параметрами .env. SMTP не настроен: email-отправка не входит в эту демонстрацию. Контейнеры и сборку необходимо проверить на ПК; в среде подготовки архивов Docker и Maven отсутствуют.

## Видео для ЛР №8

Показать репозиторий и Dockerfile/compose.yaml/Jenkinsfile; запустить Build Now, показать успешные этапы (в том числе вывод Maven с тестами); показать `docker compose -p tattoobook-ci ps`, health UP и UI на 8081. Не показывать секреты. Если времени хватает, изменить README, commit/push и показать автоматический запуск при опросе SCM.
