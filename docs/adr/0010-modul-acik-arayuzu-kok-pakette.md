# ADR-0010: Modüllerin açık arayüzü kök pakette durur

- **Durum:** Kabul edildi
- **Tarih:** 2026-12-08

## Bağlam
ADR-0001'e göre modüller birbirine yalnızca açık servis arayüzü ve domain event'leriyle ulaşır. Spring Modulith varsayılan olarak bir modülün yalnızca **kök paketini** dışarı açar; `api/`, `application/`, `domain/` ve `infrastructure/` alt paketleri modül içidir. Örneğin `ordering`, sipariş verirken kullanıcının e-postasını doğrulayıp doğrulamadığını `identity`'ye sormalı. Bu arayüzün nerede duracağı Faz 1 öncesinde açık karardı.

## Karar
- Bir modülün diğer modüllere açtığı her şey **kök paketinde** durur: servis arayüzü (`identity/IdentityApi.java`), bu arayüzün döndürdüğü record'lar ve yayınlanan event record'ları (`identity/UserDeleted.java`).
- Arayüzün uygulaması `application/` içindedir ve dışarıya görünmez.
- Kök paket küçük tutulur: Yalnızca başka bir modül gerçekten kullandığında bir tip oraya konur. Entity, repository ve controller DTO'su kök pakete konmaz.
- `@NamedInterface` kullanılmaz. `common` modülü `OPEN` kalır.

## Sonuçlar
- Artı: Spring Modulith'in varsayılanı; ek ayar yok, `ModularityTest` ihlali kendiliğinden yakalar.
- Artı: Bir modülün dışa açtığı yüzey tek klasöre bakılarak görülür.
- Eksi: Kök paketteki tipler `api/` (REST) katmanından farklıdır; isimlendirmede karışıklık olmaması için arayüz adı `<Modül>Api` biçimindedir ve REST DTO'ları asla kök pakete taşınmaz.

## Alternatifler
- **`@NamedInterface` ile ayrı alt paket** (`identity/spi/`): Daha görünür, ama her modülde ek ayar ister ve mevcut `api/` paketiyle karışabilir.
