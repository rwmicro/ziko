# L'agent des sous-titres, avec TinyASR compilé dedans. Les versions sont fixées : pour en changer,
# mettre à jour TINYASR_COMMIT et les empreintes ensemble, puis relancer test_captions.py.
FROM docker.io/library/rust:1-bookworm AS tinyasr
# https://github.com/dkaraush/tinyasr, 23 décembre 2026, GPL v3 ou plus (code et modèles).
ARG TINYASR_COMMIT=39021c5372df3d311c9968583c60331e03ab097b
WORKDIR /src
# Le dépôt porte 1,3 Go de modèles : on ne prend que le français et l'indonésien.
RUN git init -q \
 && git remote add origin https://github.com/dkaraush/tinyasr \
 && git config core.sparseCheckout true \
 && printf '%s\n' '/*' '!/models/*' '/models/fr-de.tzf.gz' '/models/id-ms.tzf.gz' '/models/silero_vad.onnx.gz' \
      > .git/info/sparse-checkout \
 && git fetch -q --depth 1 --filter=blob:none origin "$TINYASR_COMMIT" \
 && git checkout -q FETCH_HEAD
RUN printf '%s  %s\n' \
      bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226 models/fr-de.tzf.gz \
      6182c427226c7ac59e92690fb86cde8414eba8ecb41af1d048bfb19d0e552756 models/id-ms.tzf.gz \
      4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13 models/silero_vad.onnx.gz \
      | sha256sum -c - \
 && cargo rustc --release --features c-api --crate-type cdylib \
 && mkdir /opt/tinyasr \
 && gunzip models/*.gz \
 && cp models/* target/release/libtinyasr.so LICENSE /opt/tinyasr/

FROM docker.io/library/python:3.12-slim-bookworm
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 TINYASR_DIR=/opt/tinyasr
# Certificats : le SDK LiveKit en a besoin pour joindre la salle.
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY --from=tinyasr /opt/tinyasr /opt/tinyasr
COPY agent.py engines.py tinyasr_engine.py tinyasr_stt.py ./
RUN useradd --create-home agent
USER agent
CMD ["python", "agent.py", "start"]
