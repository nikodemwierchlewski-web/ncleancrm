FROM node:20-alpine AS frontend-build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM maven:3-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY --from=frontend-build /app .
RUN mvn clean package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/Nclean-blog-app-0.0.1-SNAPSHOT.jar NcleanBlog.jar
ENTRYPOINT [ "java","-jar","NcleanBlog.jar" ]
