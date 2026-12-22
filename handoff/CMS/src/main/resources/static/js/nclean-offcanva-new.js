// Po błędzie formularz wraca z wpisanymi wierszami, więc nowe dostają kolejne numery.
let qaIndex = document.querySelectorAll("#qa-container .qa-row").length;
let priceIndex = document.querySelectorAll("#price-container .price-row").length;
let currentImages = [];
let currentIndexImage = 0;

function navLinkChoice(){
    const timeOut = setTimeout(navCloseClick, 500);
};
function navCloseClick(){
    let offCanvaNavbarButtonClose = document.getElementById("navbarOffcanvaCloseButton");
    offCanvaNavbarButtonClose.click(); 
};
function addStepsField(){
    const container = document.getElementById("steps-container");
    const div = document.createElement("div");
    div.className = "input-group mb-2";
    div.innerHTML = `<input type="text" name="offcanvasHowWeClean" class="form-control" maxlength="255" placeholder="Nowy krok...">
          <button type="button" class="btn btn-danger" onclick="this.parentElement.remove()">Usuń</button>
    `;
    container.appendChild(div);
};
function addStepsKnowField(){
    const container = document.getElementById("stepsKnow-container");
    const div = document.createElement("div");
    div.className = "input-group mb-2";
    div.innerHTML = `<input type="text" name="offcanvasGoodToKnow" class="form-control" maxlength="255" placeholder="Nowy krok...">
          <button type="button" class="btn btn-danger" onclick="this.parentElement.remove()">Usuń</button>
    `;
    container.appendChild(div);
};
function addQaFields(){
    const container = document.getElementById("qa-container");
    const div = document.createElement("div");
    div.className = "qa-row border p-2 mb-2 rounded";
    div.innerHTML = `
          <div class="mb-1">
              <input type="text" name="offerqa[${qaIndex}].question" class="form-control" maxlength="255" placeholder="Pytanie">
          </div>
          <div class="mb-1">
              <textarea name="offerqa[${qaIndex}].answer" class="form-control" maxlength="255" placeholder="Odpowiedź"></textarea>
          </div>
          <button type="button" class="btn btn-sm btn-danger" onclick="this.parentElement.remove()">Usuń parę</button>
    `;
    container.appendChild(div);
    qaIndex++;
};
function addPriceFields(){
    const container = document.getElementById("price-container");
    const div = document.createElement("div");
    div.className = "price-row row g-2 mb-2 align-items-center";
    div.innerHTML = `
        <div class="col-7">
            <input type="text" name="price[${priceIndex}].itemName" class="form-control" maxlength="255" placeholder="Nazwa usługi">
        </div>
        <div class="col-3">
            <input type="text" name="price[${priceIndex}].itemPrice" class="form-control" maxlength="255" placeholder="Cena">
        </div>
        <div class="col-2">
            <button type="button" class="btn btn-danger w-100" onclick="this.closest('.price-row').remove()">Usuń</button>
        </div>
    `;
    container.appendChild(div);
    priceIndex++;
};
function openModalWithImage(index){
    currentIndexImage = index;
    const myModal = new bootstrap.Modal(document.getElementById("myModal"));
    renderSlide();
    myModal.show();
};
function renderSlide(){
    const content = document.getElementById("modalDynamicContent");
    const numberText = document.querySelector(".numberText");
    if (currentImages.length > 0) {
        content.innerHTML = `<img src="${currentImages[currentIndexImage]}"
                 class="d-block w-100 animate__animated animate__fadeIn"
                 style="max-height: 80vh; object-fit: contain;">
        `;
        numberText.innerText = `${currentIndexImage + 1} / ${currentImages.length}`;
    };
};
function changeSlide(direction){
    currentIndexImage += direction;
    if (currentIndexImage >= currentImages.length) currentIndexImage = 0;
    if (currentIndexImage < 0) currentIndexImage = currentImages.length - 1;
    renderSlide();
};
document.addEventListener("DOMContentLoaded",function(){
    let navOffcanvas = document.getElementById("offcanvasExample");
    let bsNavOffcanvas = new bootstrap.Offcanvas(navOffcanvas);
    const form = document.querySelector("form");
    const btnLivePreview = document.getElementById("btn-live-preview");
    const galleryInput = document.querySelector(`input[name="imageFiles"]`);
    document.getElementById("openNavOffcanvas").addEventListener("click", function(e) {
        e.preventDefault();
        e.stopPropagation();
        bsNavOffcanvas.toggle();
    });
    function refreshLivePreview() {
        updateText("offerHeader", "preview-offcanvasHeader");
        updateText("offerDescription", "preview-offerDescription");
        const ytUrlInput = document.querySelector(`[name="offcanvasYoutubeUrl"]`);
        if (ytUrlInput) {
            const videoId = extractYoutubeId(ytUrlInput.value);
            const iframe = document.getElementById("preview-youtube");
            if (videoId && iframe) {
                iframe.src = "https://www.youtube.com/embed/" + videoId;
            };
        }
        updateSimpleList("offcanvasHowWeClean", "preview-howWeCleanList");
        updateSimpleList("offcanvasGoodToKnow", "preview-goodToKnowList");
        updateQaPreview();
        updatePricePreview();
        if (galleryInput && galleryInput.files.length > 0) {
            updateGalleryPreview(galleryInput);
        };
    };
    if (btnLivePreview) {
        btnLivePreview.addEventListener("click", refreshLivePreview);
    };
    if (galleryInput) {
        galleryInput.addEventListener("change", function() {
            updateGalleryPreview(this);
        });
    };
    function updateText(inputName, targetId){
        const input = document.querySelector(`[name="${inputName}"]`);
        const target = document.getElementById(targetId);
        if (input && target) {
            target.innerText = input.value.trim() !== "" ? input.value : "---";
        };
    };
    function updateGalleryPreview(input){
        const container = document.getElementById("preview-gallery-container");
        if (!container || !input.files || input.files.length === 0) return;
        container.innerHTML = "";
        currentImages = [];
        Array.from(input.files).forEach((file, index) => {
            const reader = new FileReader();
            reader.onload = function (e) {
                const b64 = e.target.result;
                currentImages.push(b64);
                const col = document.createElement("div");
                col.className = "col-3";
                col.innerHTML = `
                <div class="gallery-thumb-wrapper" style="cursor:pointer;" onclick="openModalWithImage(${index})">
                    <img src="${e.target.result}"
                         class="imgModalGallery"
                         width="150"
                         height="150"
                         alt="Zdjęcie wykonanych usług Nclean">
                </div>
                `;
                container.appendChild(col);
            };
            reader.readAsDataURL(file);
        });
    };
    function updateSimpleList(inputName,targetId){
        const container = document.getElementById(targetId);
        container.innerHTML = "";
        const inputs = document.querySelectorAll(`input[name="${inputName}"]`);

        inputs.forEach((input) => {
            if (input.value.trim() !== "") {
              container.innerHTML += `<li class="howCleanLi"><i class="bi bi-check-lg howCleanIcons"></i> ${input.value}</li>`;
            }
        });
    };
    function updateQaPreview(){
        const container = document.getElementById("preview-qaList");
        container.innerHTML = "";
        const questions = document.querySelectorAll('input[name*=".question"]');
        questions.forEach((q, index) => {
            const a = document.querySelector(`textarea[name="offerqa[${index}].answer"]`);
            if (q.value || (a && a.value)) {
              container.innerHTML += `
              <div class="qa-item">
                    <div class="question"><p class="questionText">${q.value}</p></div>
                    <div class="answer"><p class="answerText">${a ? a.value : ""}</p></div>
              </div>`;
            }
        });    
    };
    function updatePricePreview(){
        const tbody = document.getElementById("preview-priceTableBody");
        tbody.innerHTML = "";
        const items = document.querySelectorAll('input[name*=".itemName"]');
        items.forEach((item, index) => {
            const price = document.querySelector(`input[name="price[${index}].itemPrice"]`);
            if (item.value || (price && price.value)) {
                tbody.innerHTML += `
                    <tr>
                        <td class="offerPriceTableTd">${item.value}</td>
                        <td class="offerPriceTableTd">${price ? price.value : ""}</td>
                    </tr>`;
            }
        });
    };
    function extractYoutubeId(url){
        if (!url) return null;
        const regExp = /^.*(youtu.be\/|v\/|u\/\w\/|embed\/|watch\?v=|\&v=)([^#\&\?]*).*/;
        const match = url.match(regExp);
        return match && match[2].length === 11 ? match[2] : url;
    };
});