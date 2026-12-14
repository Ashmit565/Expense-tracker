# 💰 Expense Tracker

A Full Stack Expense Tracking Web Application built using **Spring Boot, React.js, and MySQL** to manage personal finances efficiently.

---

## 🚀 Features

- User Registration & Login
- JWT Authentication
- Email Verification & Password Reset
- Income & Expense Management
- Dashboard & Monthly Statistics
- Budget Management
- Transaction History
- Admin Panel (Users, Categories & Transactions)

---

## 🛠 Tech Stack

**Frontend**
- React.js
- JavaScript
- HTML
- CSS
- Axios

**Backend**
- Java
- Spring Boot
- Spring Security
- Spring Data JPA
- REST API
- JWT

**Database**
- MySQL

---

## ⚙️ Setup

### Backend

Configure `application.properties`

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/expensetracker
spring.datasource.username=root
spring.datasource.password=${DB_PASSWORD}

spring.mail.username=${SMTP_USERNAME:}
spring.mail.password=${SMTP_PASSWORD:}
```

Set `DB_PASSWORD`, `JWT_SECRET` (a Base64-encoded secret), `SMTP_USERNAME`, and `SMTP_PASSWORD` in the backend environment.

Run:

```bash
mvn spring-boot:run
```

### Frontend

```bash
cd frontend
npm install
npm start
```

Open:

```
http://localhost:3000
```

---

For a hosted setup, set `APP_FRONTEND_ORIGIN` on the backend to the frontend origin, and set `REACT_APP_API_BASE_URL` before building the frontend to the API URL ending in `/mywallet`.

## 📌 Modules

- Authentication
- Dashboard
- Transactions
- Categories
- Budget
- Statistics
- User Profile
- Admin Panel

---

## 📚 Learning

This project demonstrates:

- Full Stack Development
- REST APIs
- JWT Authentication
- CRUD Operations
- React + Spring Boot Integration
- MySQL Database Management



