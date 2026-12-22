# Siluet + Ktor storefront

Two shops served by one Ktor application, picked by the host name. Each has its own Siluet theme in `src/main/resources/themes/<shop>`: its own layout, sections, translations and CSS, rendered from the same page models:

```shell
./gradlew :examples:ktor-storefront:run
```

- <http://aurora.localhost:8080>: outdoor gear, a bold storefront with a product grid; prices in PLN, Polish by default
- <http://nord.localhost:8080>: a coffee roaster, a quiet one-column menu; prices in EUR, English by default

Most browsers resolve `*.localhost` to your machine. With `curl`, pass the host: `curl -H "Host: nord.localhost" localhost:8080`.

Things to try:

- `?lang=pl` or `?lang=en` switches the language; without it, the `Accept-Language` header of your browser decides.
- `/products/no-such-product` renders the shop's 404 page; `http://localhost:8080` is not a shop at all.
- Edit a template, a translation or `style.css` under `src/main/resources/themes` and reload the page: the change shows without a restart.
- Break a template, e.g. `{{ item.price | money(dispaly = "code") }}` in `themes/aurora/components/productCard.html`, and reload: the error shows as a page with the full path of the file and the line, instead of a bare 500.

`./gradlew run` starts the application in Ktor's development mode and passes the directory of the theme sources (`-Dstorefront.themes`), so the themes are read from disk with `FileSystemSiluetAssetLoader` and the Siluet plugin clears their cache before every render. Started any other way, e.g. from the `main` function in your IDE, the application reads the themes from the classpath like it would in production; add `-Dio.ktor.development=true -Dstorefront.themes=<path to src/main/resources/themes>` to the run configuration to get the same.
