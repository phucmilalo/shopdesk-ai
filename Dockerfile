FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Tải thư viện ở bước riêng: chỉ sửa code thì Docker dùng lại kết quả bước này
RUN ./mvnw -B -ntp dependency:go-offline
COPY src src
# Test đã chạy trong CI, và test cần Docker nên không chạy được ở đây
RUN ./mvnw -B -ntp package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app
USER app
COPY --from=build /build/target/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
