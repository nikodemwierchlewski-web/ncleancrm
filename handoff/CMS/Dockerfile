FROM node:20-alpine AS frontend-build
WORKDIR /app
COPY package*.json ./
RUN npm install
COPY . .
RUN ls -la node_modules
# RUN ls -d node_modules/bootstrap/scss/bootstrap.scss
RUN npm run build

FROM maven:3-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY --from=frontend-build /app .
RUN mvn clean package -DskipTests

# FROM openjdk:17-jdk-oracle
FROM openjdk:17.0.1-jdk-oracle
WORKDIR /app
COPY --from=build /app/target/Nclean-blog-app-0.0.1-SNAPSHOT.jar NcleanBlog.jar
ENTRYPOINT [ "java","-jar","NcleanBlog.jar" ]