FROM node:20-alpine AS frontend_build
WORKDIR /src
COPY blog-community/package*.json ./blog-community/
RUN cd blog-community && npm install && chmod -R +x /src/blog-community/node_modules/.bin/
COPY blog-community ./blog-community
RUN cd blog-community && chmod -R +x /src/blog-community/node_modules/.bin/ && npm run build

FROM nginx:1.27-alpine
COPY deploy/nginx/nginx.conf /etc/nginx/nginx.conf
COPY --from=frontend_build /src/blog-community/dist /usr/share/nginx/html
