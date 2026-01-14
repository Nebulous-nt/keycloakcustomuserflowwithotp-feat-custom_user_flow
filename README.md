# KeycloakCustomUserFlowWithOTP

A self-contained Keycloak standalone extension that implements a secure custom user registration flow with SMS-based OTP verification, backed by Kafka for reliable and scalable message delivery.

This project extends Keycloak’s authentication SPI to enforce OTP verification during registration, prevent incomplete or abandoned registrations, and clean up unverified users safely.

---

## Table of Contents

- [What the Project Does](#what-the-project-does)
- [Why the Project Is Useful](#why-the-project-is-useful)
- [Getting Started](#getting-started)
  - [Prerequisites](#prerequisites)
  - [Keycloak Standalone Setup](#keycloak-standalone-setup)
  - [Keycloak Docker Compose Setup](#Keycloak-Docker-Compose-Setup)
  - [Build and Deploy](#build-and-deploy)
  - [Keycloak Admin Configuration](#keycloak-admin-configuration)
  - [Kafka Setup](#kafka-setup)
- [How the Flow Works](#how-the-flow-works)
- [Getting Help](#getting-help)
- [Maintainers & Contributing](#maintainers--contributing)

---

## What the Project Does

This project provides a custom Keycloak registration flow that enforces SMS OTP verification before allowing a user account to become active.

It introduces several custom SPI components:

- **FormAction** – Cleans up stale, unverified users during registration  
- **Authenticator** – Generates and validates OTPs, sends them via Kafka  
- **RequiredAction** – Blocks login for users who abandon registration  
- **Kafka Producer** – Publishes OTP messages to a Kafka topic  
- **FreeMarker Theme** – Renders a custom OTP input form  

All components are packaged as a single JAR and deployed into Keycloak standalone mode.

---

## Why the Project Is Useful

🔐 **Stronger Security**  
Enforces phone number verification before account activation.

🚫 **Prevents Ghost Users**  
Automatically blocks or removes unverified users who abandon registration.

📩 **Scalable OTP Delivery**  
Kafka decouples OTP generation from SMS delivery providers.

🔧 **Fully Customizable Flow**  
Built using official Keycloak SPIs and authentication flows.

🚀 **Production-Ready Architecture**  
Designed for high-volume registration systems.

---

## Getting Started

### Prerequisites

- Java 17 or 21  
- Maven 3.8+  
- Keycloak 26.x (standalone distribution)  
- Kafka (local or remote cluster)  
- Docker (optional, for Kafka setup)
### Verify installations:
```
java -version
mvn -version
git --version
```
---

### Keycloak Standalone Setup

#### Download and extract Keycloak

```bash
unzip keycloak-26.4.6.zip
cd keycloak-26.4.6
```

#### Configure Keycloak

Edit the official configuration file:

```text
conf/keycloak.conf
```

Insert those `key=value` properties for Custom OTP SPI Configuration:
```
spi-authenticator-sms-registration-otp-kafka-bootstrap-servers=localhost:9092
spi-authenticator-sms-registration-otp-kafka-otp-topic=otp_registrations
spi-authenticator-sms-registration-otp-kafka-acks=all
spi-authenticator-sms-registration-otp-kafka-retries=3
```

### Keycloak Docker Compose Setup

For a containerized setup with PostgreSQL and Kafka, use Docker Compose.

#### Create .env file

Create a `.env` file in the project root with the following variables:

```
KC_BOOTSTRAP_ADMIN_USERNAME= admin
KC_BOOTSTRAP_ADMIN_PASSWORD= admin
KC_DB= postgres
KC_DB_URL= jdbc:postgresql://postgres:5432/keycloak
KC_DB_USERNAME= keycloak
KC_DB_PASSWORD= password

KAFKA_BOOTSTRAP_SERVERS= kafka:29092
KAFKA_OTP_TOPIC= otp_registrations
KAFKA_ACKS= all
KAFKA_RETRIES= 3
KAFKA_REQUEST_TIMEOUT_MS= 30000
```

#### Run Docker Compose

To start the services:

```bash
docker compose up
```
This will start Keycloak on port 8080, PostgreSQL, and Kafka. Proceed with the Keycloak Admin Configuration as described below.

---

### Build and Deploy

#### Clone the repository

```bash
git clone https://gitlab.niyatconsultancy.com/cms/keycloakcustomuserflowwithotp.git
cd <project-directory>
```

#### Build the provider JAR

```bash
mvn clean package
```
After Maven run from the project root:
it will generate a JAR file in:
```bash
target/
└── keycloak_sms_otp.jar

```


#### Deploy to Keycloak

```bash
cp target/*.jar <KEYCLOAK_HOME>/providers/
```

#### Start (or rebuild) Keycloak

```bash
bin/kc.sh build
bin/kc.sh start
```

*(Use `bin\kc.bat start`  or bin/kc.bat start-dev for development mode
on Windows)*

---

### Keycloak Admin Configuration

#### 1. Enable User Registration

- Realm Settings → **Login**
- Enable **User registration**
- Save changes

---
### Keycloak Admin Configuration

#### 1. Enable User Registration

- Realm Settings → **Login**
- Enable **User registration**
- Save changes

---

#### 2. Configure Login Theme

- Realm Settings → **Themes**
- Set:
  - **Login theme**: `wanza`
- Click **Save**

This ensures the custom FreeMarker templates (including the SMS OTP form) are rendered using the `wanza` theme.

#### 3. Configure User Profile Attributes

Keycloak uses the **User Profile** feature to control registration fields and account-type–specific attributes.

Navigate to:

**Realm Settings → User Profile**

##### Account Types

- **Personal** and **Company** account types are configured using account-type logic.

##### Required Attributes (Personal & Company)

###### Phone Number
- **Attribute name**: `PhoneNumber`
- **Display name**: Phone Number
- **Required**: ✅ ON
- **Required for**: Personal, Company
- **Validation**: Regex recommended(E.164 format)
- **Annotation**:
  ```text
  kc.input.type = tel

###### Email
- **Attribute name**: `email`
- **Required**: ✅ ON
- **Required for**: Personal, Company

##### Optional Attributes (All Account Types)

###### First Name
- **Attribute name**: `firstName`
- **Required**: ❌ OFF

###### Last Name
- **Attribute name**: `lastName`
- **Required**: ❌ OFF

##### Company-Specific Attribute

###### Company Name
- **Attribute name**: `companyName`
- **Display name**: Company Name
- **Required**: ✅ ON
- **Required for**: Company account type only

This attribute is shown only when the **Company** account type is selected.

---
#### 4. Register Required Action

- Authentication → **Required Actions**
- Click **Register**
- Select **Verify Phone Number**
- Ensure it is **Enabled**

---

#### 5. Configure Registration Flow

- Authentication → **Flows**
- Copy the built-in **Registration** flow
- Rename it (e.g. **SMS Registration with OTP**)
- Add executions in **this exact order**:

| Order | Component Name                  | Type | Requirement | Notes                                           |
|------:|--------------------------------|------|-------------|-------------------------------------------------|
| 1     | Registration Page              | Form | REQUIRED    | The default registration form.                  |
| 2     | Phone Number Verification Form | Step | REQUIRED    | Crucial: Must be BEFORE "User Creation".        |
| 3     | Registration User Creation     | Step | REQUIRED    | Creates the user in DB.                         |
| 4     | SMS OTP (Registration)         | Step | REQUIRED    | Sends the OTP & Adds Blocker.                   |


⚠️ **Order matters** — the FormAction must run before user creation.

---

#### 6. Bind the Flow

- Authentication → **Bindings**
- Set **Registration Flow** to your custom flow
- Save

---

### Kafka Setup

#### Kafka Topic

```text
otp_registrations
```

#### Producer

- Embedded in the Keycloak provider
- Sends:
  ```json
  { "PhoneNumber": "...", "otp_code": "..." }
  ```

#### Consumer

- External microservice **or**
- Console consumer (Windows example):

```bat
kafka-console-consumer.bat ^
  --topic otp_registrations ^
  --bootstrap-server localhost:9092 ^
  --from-beginning
```

#### SMS Delivery

- Implemented outside Keycloak
- Consumes Kafka messages and calls SMS provider APIs

---

## How the Flow Works (Account-Type Aware)

1. **User Starts Registration**
   - User selects an **Account Type**:
     - **Personal**
     - **Company**
   - Registration form dynamically adapts:
     - **Personal**: Username, Phone Number, Email
     - **Company**: Username, Phone Number, Email, Company Name
   - `firstName` and `lastName` are optional.

2. **FormAction – Pre-User-Creation Cleanup**
   - The **Phone Number Verification (FormAction)** executes **before user creation**.
   - It checks if a user already exists with:
     - The same email or username
     - `phone_verified = false`
   - If such a user exists:
     - The stale user is **deleted**
     - Registration is allowed to continue cleanly.

3. **User Creation**
   - Keycloak creates the user with:
     - `phone_verified = false`
     - Account-type–specific attributes:
       - `companyName` (Company accounts only)
   - The user is persisted in the database but **not yet trusted**.

4. **Authenticator – OTP Generation & Enforcement**
   - **SMS OTP (Registration Authenticator)** is triggered.
   - Actions performed:
     - Generates a one-time password (OTP)
     - Publishes `{ PhoneNumber, otp_code }` to Kafka
     - Adds the **Unverified User Blocker** required action
     - Redirects the user to the custom OTP form  
       (`sms-otp-form.ftl`, rendered via the `wanza` login theme)

5. **OTP Submission & Validation**
   - User enters the OTP received via SMS.
   - On successful validation:
     - `phone_verified` is set to `true`
     - The **Unverified User Blocker** action is removed
     - Registration completes successfully.

6. **Abandoned Registration Protection**
   - If the user abandons registration before OTP verification:
     - The account remains unverified.
   - On any future login attempt:
     - **Unverified User Blocker (RequiredAction)** triggers
     - Access is denied with:
       > *“Registration incomplete. Please register again.”*
   - User must restart registration to proceed.

---

## Getting Help

- 📘 **Usage Guide**: See `USAGE.md`
- 🐞 **Issues**: Use the GitLab Issues tracker
- 📚 **Keycloak Docs**: https://www.keycloak.org/documentation

---

## Maintainers & Contributing

Maintained by **Project Maintainer(s)**.

Contributions are welcome:
- Fork the repository
- Create a feature branch
- Submit a merge request
- Follow guidelines in `CONTRIBUTING.md`


## Add your files

- [ ] [Create](https://docs.gitlab.com/ee/user/project/repository/web_editor.html#create-a-file) or [upload](https://docs.gitlab.com/ee/user/project/repository/web_editor.html#upload-a-file) files
- [ ] [Add files using the command line](https://docs.gitlab.com/ee/gitlab-basics/add-file.html#add-a-file-using-the-command-line) or push an existing Git repository with the following command:

```
cd existing_repo
git remote add origin https://gitlab.niyatconsultancy.com/cms/keycloakcustomuserflowwithotp.git
git branch -M main
git push -uf origin main
```

## Integrate with your tools

- [ ] [Set up project integrations](https://gitlab.niyatconsultancy.com/cms/keycloakcustomuserflowwithotp/-/settings/integrations)

## Collaborate with your team

- [ ] [Invite team members and collaborators](https://docs.gitlab.com/ee/user/project/members/)
- [ ] [Create a new merge request](https://docs.gitlab.com/ee/user/project/merge_requests/creating_merge_requests.html)
- [ ] [Automatically close issues from merge requests](https://docs.gitlab.com/ee/user/project/issues/managing_issues.html#closing-issues-automatically)
- [ ] [Enable merge request approvals](https://docs.gitlab.com/ee/user/project/merge_requests/approvals/)
- [ ] [Set auto-merge](https://docs.gitlab.com/ee/user/project/merge_requests/merge_when_pipeline_succeeds.html)

## Test and Deploy

Use the built-in continuous integration in GitLab.

- [ ] [Get started with GitLab CI/CD](https://docs.gitlab.com/ee/ci/quick_start/index.html)
- [ ] [Analyze your code for known vulnerabilities with Static Application Security Testing (SAST)](https://docs.gitlab.com/ee/user/application_security/sast/)
- [ ] [Deploy to Kubernetes, Amazon EC2, or Amazon ECS using Auto Deploy](https://docs.gitlab.com/ee/topics/autodevops/requirements.html)
- [ ] [Use pull-based deployments for improved Kubernetes management](https://docs.gitlab.com/ee/user/clusters/agent/)
- [ ] [Set up protected environments](https://docs.gitlab.com/ee/ci/environments/protected_environments.html)

***
