<div align="center">

# H A E R I N

### There's always a place at our table.

**An AI-powered international grocery and culinary experience.**

![HAERIN Homepage](./haerin-homepage.png.png)

![Java](https://img.shields.io/badge/Java-25-ED8B00?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![React](https://img.shields.io/badge/React-20232A?style=flat-square&logo=react)
![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=flat-square&logo=typescript&logoColor=white)
![Python](https://img.shields.io/badge/Python-3776AB?style=flat-square&logo=python&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=flat-square&logo=docker&logoColor=white)

</div>

## About HAERIN

I developed HAERIN to solve a simple everyday problem:

**What can I cook with what I already have at home?**

HAERIN combines grocery shopping, cultural food discovery,
interactive cooking, and artificial intelligence into one platform.

My vision was to transform ordinary grocery shopping into a
personalized culinary experience while connecting people
with flavors from around the world.

## Key Features

| Feature | Description |
|---|---|
| Grocery Market | Browse, search, filter, and shop 45 products. |
| Culinary Atlas | Discover six international food cultures. |
| Cooking Studio | Interactive cooking experiences across 12 recipes. |
| AI Personal Chef | Personalized recommendations based on ingredients, budget, cuisine, and cooking time. |
| Shopping Cart | Manage grocery products and quantities. |
| Checkout & Orders | Transactional checkout, order history, and downloadable receipts. |
| Authentication | Secure registration, login, and customer profiles. |

## Explore the World Through Food

🇰🇷 South Korea · 🇯🇵 Japan · 🇨🇳 China · 🇪🇹 Ethiopia · 🇮🇹 Italy · 🇲🇽 Mexico

## System Architecture

![HAERIN System Architecture](./haerin-architecture.png)

## Artificial Intelligence

HAERIN uses a hybrid recommendation system that combines
traditional backend business logic with local AI models.

- Semantic recipe search using Nomic vector embeddings.
- Natural language interpretation of customer preferences.
- Ingredient-based recipe recommendations.
- Backend validation of prices, budgets, and inventory.
- Gemma 3 selection of verified recommendation explanations.
- Reliable fallback behavior when AI is unavailable.

Artificial intelligence enhances the customer experience
while the backend remains responsible for business logic
and verified data.

## Engineering Highlights

- Layered Spring Boot architecture.
- RESTful API design.
- Object-oriented programming.
- JPA and Hibernate persistence.
- Relational database with 15 tables.
- Spring Security, JWT authentication, and BCrypt password hashing.
- Transactional checkout and inventory management.
- Historical order snapshots and pagination.
- Docker-based application infrastructure.

## Testing & Quality Assurance

| Test Suite | Result |
|---|---|
| Java Backend | 924 passed |
| React Frontend | 104 passed |
| Python AI Service | 51 passed |
| Browser Testing | 18 passed |

**1,079 passing backend, frontend, and AI service tests,
plus browser and Docker integration testing.**

## Getting Started

### Clone the Repository

```bash
git clone https://github.com/Selam1431/HAERIN.git
cd HAERIN
```

Create a local `.env` using `.env.example` and configure
your database credentials and JWT secret.

### Start the Backend

```bash
docker compose up --build -d
```

### Start the Frontend

```bash
docker compose -f frontend/compose.yaml up --build -d
```

| Service | Address |
|---|---|
| HAERIN Website | http://localhost:3000 |
| Spring Boot API | http://localhost:8080 |

For AI-powered features, install Ollama and the required models:

```bash
ollama pull gemma3:4b
ollama pull nomic-embed-text:latest
```

Enable the AI features in your local `.env` configuration
before starting the API.

## Project Management & Documentation

- [GitHub Project Board](https://github.com/users/Selam1431/projects/3)
- [API Specifications](./openapi.yaml)
- [Frontend Documentation](./frontend/README.md)
- [AI Personal Chef Documentation](./docs/CHEF.md)






---

<div align="center">

**HAERIN — Bringing the world to your table.**

</div>
