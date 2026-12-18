# Payment System

## About The Project

Microservice-based payment system for administration users, payment cards, orders and process user payments.


## Technology Stack

- Java 21
- Spring Boot
- Spring Security
- Spring Cloud Gateway
- Gradle
- PostgreSQL
- MongoDB
- Redis
- Docker
- Apache Kafka
- React
- Bootstrap 5


## Microservices

`core-auth-service`
`core-user-service`
`payment-service`
`product-service`
`order-service`
`payment-service`
`api-gateway`

## Getting Started

Start system under docker with following command:
`docker compose --profile full up -d`

to run backend only, execute:
`docker compose --profile backend up -d`

to run ui only, execute:
`docker compose --profile ui up -d`

Don't forget create .env file in payment-system folder with docker-compose file filling your 
values like this:

<details>
  <summary><b>.env file example</b></summary>
USER_SERVICE_URL=http://core-user-service:8080
USER_SERVICE_PORT=8080
USER_SERVICE_DB_HOST=user-service-db
USER_SERVICE_DB_NAME=user_db
USER_SERVICE_DB_PORT=5432
USER_SERVICE_DB_USERNAME=db_username
USER_SERVICE_DB_PASSWORD=db_password


AUTH_SERVICE_URL=http://core-auth-service:8081
AUTH_SERVICE_PORT=8081
AUTH_SERVICE_DB_HOST=auth-service-db
AUTH_SERVICE_DB_NAME=auth_db
AUTH_SERVICE_DB_PORT=5433
AUTH_SERVICE_DB_USERNAME=db_username
AUTH_SERVICE_DB_PASSWORD=db_password

PRODUCT_SERVICE_URL=http://payment-system-product-service:8082
PRODUCT_SERVICE_PORT=8082
PRODUCT_SERVICE_DB_HOST=product-service-db
PRODUCT_SERVICE_DB_NAME=product_db
PRODUCT_SERVICE_DB_PORT=5434
PRODUCT_SERVICE_DB_USERNAME=db_username
PRODUCT_SERVICE_DB_PASSWORD=db_password


ORDER_SERVICE_URL=http://payment-system-order-service:8083
ORDER_SERVICE_PORT=8083
ORDER_SERVICE_DB_HOST=order-service-db
ORDER_SERVICE_DB_NAME=order_db
ORDER_SERVICE_DB_PORT=5435
ORDER_SERVICE_DB_USERNAME=db_username
ORDER_SERVICE_DB_PASSWORD=db_password


PAYMENT_SERVICE_URL=http://payment-system-payment-service:8084
PAYMENT_SERVICE_PORT=8084
PAYMENT_SERVICE_MONGO_DB_HOST=payment-service-payment-mongodb
PAYMENT_SERVICE_MONGO_DB_NAME=payment_db
PAYMENT_SERVICE_MONGO_DB_PORT=27017
PAYMENT_SERVICE_MONGO_DB_USERNAME=db_username
PAYMENT_SERVICE_MONGO_DB_PASSWORD=db_password


EXTERNAL_BANK_HOST=fake-bank
EXTERNAL_BANK_PORT=8085

AUTH_KEY_CLOAK_SERVICE_URL=http://keycloak-service:8086
AUTH_KEY_CLOAK_SERVICE_DB_NAME=auth_cloak_db
AUTH_KEY_CLOAK_SERVICE_PORT=8086
AUTH_KEY_CLOAK_SERVICE_DB_USERNAME=auth_cloak_username
AUTH_KEY_CLOAK_SERVICE_DB_PASSWORD=auth_cloak_password
AUTH_KEY_CLOAK_ADMIN_USER=auth_cloak_admin_user
AUTH_KEY_CLOAK_ADMIN_PASSWORD=auth_cloak_admin_password
AUTH_KEY_CLOAK_HOSTNAME=http://localhost:8100

API_GATE_WAY_SERVICE_PORT=8100


VITE_BACKEND_API_URL=http://localhost:8100


KAFKA_HOST_PORT=kafka:29092

CARD_SECRET_KEY=fF7vJ3wM3zP6qR8sT1uV4xZ6aB9cD2eF3gH6jK9mN1o=

SHOW_SQL=true

REDIS_SECRET_PASSWORD=redis_password

JWT_ACCESS_EXPIRATION=900
JWT_PRIVATE_EXPIRATION=86400
JWT_AUTH_DOMAIN=localhost

PRIVATE_KEY=MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQCow35d2rcOBswcGiPIQC9huGcQXD544oc340OabBA7/G9N5nWWOJLOzbA8IFbAPb9G4/NfwEmMI2+T+hLAq0ltrHFXnp54IqrlFhpfQaH/g8cCc5ePZSnkCO1S/aI8oDd9cuBoI5//0v4L58G+hXVyjp3vItTyPo+QzYys38q2fO5a4Sd0894iqrooP4YPZNjcGE8SN0VDOCMY81MUzgneGIaOL0508w/WcIbrnOM0WXHqE+ekhIDZ2+YCuah/NBiHm33IYtaWzCYPcWN37E09fvho3CXZ4HobmO2WsYC1E41CSu1WDWqcqZFt3cVisajDsj7kiW8sYEoWXLVYfSRdAgMBAAECggEAA64VopbLG0AchyKuc+arEdVbUVDtn3sIafh88tBXRJ5DJWlN2EYotLU+r0+g4frGtxVFQJSDwLhMwybhbfhI4YkbL0cFxhwIFXbsrCCVLNTzC+jjiGyIjrt/b1SZYHs5kopPfeiES+gOLZ9yta9D1HPAhQ8sTRGpAEZB18reflRZw/+ufC+hMW/3GmhC6dIvLkDwpvRg/RfiliijNEsGWIvl+9XvA48blgQtP/5NqfRZCYKcDkCfguhZRftQ082mPGOJbnPshR/vZ8AAYaQ3eNgFLgru5nm93Cte21+CgFt1y1zkCDmKphnozsvjEuwR4j/w4oP2GYJaIbX56u90wQKBgQDt9h+0WVefKvWdzwfCIajtbvF0pwIRdyZ2j0lsGgKfoTKm96KTkhWppCKy6QrWfXw45J2ywn3OFd91BYs5mWb3Lx5b3/WNE4QR2rUtcoDeEcpzts44xw0mSwSkk3kg0yxxM6OmjI5gxCg1n7QoFXY+0211mIFejydZ8hSQBqeUnQKBgQC1joTJAyNC6VklqBOoJdiFduSeotqR3QUd/1xNIR5UeZxv7fuY5YAO8zdQWDe8rxl5PLLoKbF40xajLWmkVVy+0GqI1pWCDSJ0fPk2jELxtIGvLykXHLZWO+4K3leU4rsPT4Mf9CHdnk47TNJLRtjVljHdBlDF/pOSChQsYapiwQKBgQCsoEs5s0J8ZlbOR51SOMbqj/w76tf2QaC2i5XxBSF4GiG7vJPFSEnMyhSeA69oEJpoT3kTcEKBmZ6EryPkAiQPF7CHZ/4jfM/nf+jFcnaIIxHiRfBuggBJEkzo808BABESgiqrLPYwvryIwjWYipFAXHLgx2S6a1FZz+MY5Kr3hQKBgQCi2J1zqzPSjXkflJ1lAeUu+RBg1dPUZ3lyiZyhteX9gUL3Bm/YmWl+f1sK3sXHoQrpOq+CG/uKU1QHsvEBrGtO36Pe7xIVH3DbKUljSvW01OJJXrStfVxzBrgh2YKXEbMVLY2AeLpzjM3A1Mv/JyHQmjJJfKOwpAJ7SD0F/egVQQKBgC4Yr6x0teQ7wnGhLGhyNnbmtQTMNM153VOUqHdHsUfMQJJlsvXJcS3M/j3KIFBRY0Yp0pVJBqXV4RIi9PK950J1EwSDZNR/KtwBi5AQqNprNVoj+D7suP5awTLwftELbbXIHYuvN8w2HOROg9qqMfztpSyh9ZL2nfHbGykcatSC

ADMIN_INIT_SECRET=Admin_init_secret

SONAR_HOST_URL=https://www.sonarsource.com
SONAR_TOKEN=e4d9f4f803f50eecf239c693ebb8f0833f8aef63

</details>

**<font color="red">Don't forget to change values from example above!!!Especially passwords and secrets.</font>**
