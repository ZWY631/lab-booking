/**
 * 下拉选项用：分页接口每页最多 100 条（接口说明 1.2）。
 * 逐页请求，直到取回的条数达到 total 或某一页为空，返回全部记录。
 * @param {(query: object) => Promise<{ list: any[], total: number }>} fetcher
 * @param {object} query 除 page/size 以外的查询参数
 */
export async function fetchAllPages(fetcher, query = {}) {
  const size = 100
  const all = []
  let page = 1
  for (;;) {
    const data = await fetcher({ ...query, page, size })
    const list = Array.isArray(data?.list) ? data.list : []
    all.push(...list)
    const total = Number(data?.total ?? all.length)
    if (list.length === 0 || all.length >= total) break
    page += 1
    if (page > 1000) break // 防御：避免后端异常时无限请求
  }
  return all
}
