#!/usr/bin/env bash
# Actualiza el servicio en Swarm sin corte. Si la version nueva falla, Swarm hace rollback
# y este script termina con error.
source "$(dirname "$0")/common.sh"
: "${SERVICE:?}" "${REGISTRY:?}" "${GITHUB_SHA:?}"

MANAGER=$(stack_output ManagerInstanceId)
IMAGE="$REGISTRY/incendios/$SERVICE:$GITHUB_SHA"

ssm_run "$MANAGER" "
set -eu
if ! docker service inspect incendios_$SERVICE >/dev/null 2>&1; then
  echo 'AVISO: la imagen se publico, pero el stack aun no existe. Ejecuta el pipeline de infraestructura.'
  exit 0
fi
aws ecr get-login-password --region $AWS_REGION | docker login --username AWS --password-stdin $REGISTRY >/dev/null 2>&1
docker service update --quiet --detach=false --with-registry-auth --image $IMAGE incendios_$SERVICE >/dev/null || true
# Swarm vigila cada replica (monitor: 60s), asi que el resultado final puede tardar unos minutos.
estado=updating
for i in \$(seq 84); do
  estado=\$(docker service inspect incendios_$SERVICE --format '{{if .UpdateStatus}}{{.UpdateStatus.State}}{{end}}')
  case \"\$estado\" in updating|rollback_started) sleep 5 ;; *) break ;; esac
done
actual=\$(docker service inspect incendios_$SERVICE --format '{{.Spec.TaskTemplate.ContainerSpec.Image}}')
docker service ps incendios_$SERVICE --filter desired-state=running
echo \"Imagen: \$actual | Estado: \$estado\"
case \"\$actual\" in $IMAGE*) ;; *) echo 'ERROR: hubo rollback'; exit 1 ;; esac
[ \"\$estado\" = completed ] || [ -z \"\$estado\" ]
"
